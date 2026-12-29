#include "lan_link.h"
#if defined(SCCS_LAN_ENABLED) && SCCS_LAN_ENABLED
#if __has_include("lan_demo_secret.h")
#include "lan_demo_secret.h"
#endif
#ifndef SCCS_LAN_KEY
#define SCCS_LAN_KEY ""
#endif
#include <WiFi.h>
#include <WebServer.h>
#include <ESPmDNS.h>
#include <esp_system.h>
#include <esp_wifi.h>
#include <mbedtls/md.h>

namespace {
WebServer http(80);
String boot;
uint32_t counter = 0;
bool started = false, ap = false;
unsigned long startAt = 0, connectedAt = 0, lastRetry = 0;

String mac(const String& data) {
    unsigned char out[32];
    const auto* info = mbedtls_md_info_from_type(MBEDTLS_MD_SHA256);
    if (!info || mbedtls_md_hmac(info, (const unsigned char*)SCCS_LAN_KEY,
            strlen(SCCS_LAN_KEY), (const unsigned char*)data.c_str(), data.length(), out)) return "";
    const char* hex = "0123456789abcdef";
    char result[65];
    for (int i = 0; i < 32; ++i) {
        result[i * 2] = hex[out[i] >> 4]; result[i * 2 + 1] = hex[out[i] & 15];
    }
    result[64] = 0;
    return String(result);
}

bool equalMac(const String& a, const String& b) {
    if (a.length() != 64 || b.length() != 64) return false;
    unsigned char diff = 0;
    for (int i = 0; i < 64; ++i) diff |= a[i] ^ b[i];
    return diff == 0;
}

void signedReply(uint32_t n, int status, const String& body) {
    String signature = mac(boot + "|" + String(n) + "|" + String(status) + "|" + body);
    http.sendHeader("X-SCCS-MAC", signature);
    http.sendHeader("Cache-Control", "no-store");
    http.send(status, "application/json", body);
}

bool authorize(const char* method, const char* path, const String& body, uint32_t& n) {
    String value = http.header("X-SCCS-Counter");
    if (!value.length() || value.length() > 10 || http.header("X-SCCS-Boot") != boot) return false;
    uint64_t parsed = 0;
    for (unsigned i = 0; i < value.length(); ++i) {
        if (value[i] < '0' || value[i] > '9') return false;
        parsed = parsed * 10 + value[i] - '0';
    }
    if (parsed > UINT32_MAX || parsed <= counter) return false;
    n = (uint32_t)parsed;
    if (!equalMac(http.header("X-SCCS-MAC"),
            mac(boot + "|" + String(n) + "|" + method + "|" + path + "|" + body))) return false;
    counter = n;
    return true;
}

bool onSetupInterface() {
    return ap && http.client().localIP() == WiFi.softAPIP();
}

void setupRoutes() {
    http.on("/setup", HTTP_GET, [] {
        if (!onSetupInterface()) { http.send(403); return; }
        http.sendHeader("Cache-Control", "no-store");
        http.send(200, "text/html; charset=utf-8",
            "<!doctype html><meta name='viewport' content='width=device-width,initial-scale=1'>"
            "<h2>SCCS Wi-Fi setup</h2><form method='post' action='/setup'>"
            "<p>Wi-Fi 2.4 GHz <input name='ssid' required maxlength='32'></p>"
            "<p>Password <input name='password' type='password' maxlength='63'></p>"
            "<button>Connect</button></form><p id='ip'></p>");
    });
    http.on("/setup", HTTP_POST, [] {
        if (!onSetupInterface()) { http.send(403); return; }
        String ssid = http.arg("ssid"), password = http.arg("password");
        if (!ssid.length() || ssid.length() > 32 || password.length() > 63) {
            http.send(400, "text/plain", "Invalid Wi-Fi settings"); return;
        }
        WiFi.persistent(true);
        WiFi.begin(ssid.c_str(), password.c_str());
        http.sendHeader("Cache-Control", "no-store");
        http.send(200, "text/html",
            "<!doctype html><meta name='viewport' content='width=device-width,initial-scale=1'>"
            "<p>Connecting. Keep this page open.</p><p id='ip'></p><script>"
            "setInterval(async()=>{try{let r=await fetch('/setup/status');"
            "let s=await r.json();document.getElementById('ip').textContent="
            "s.ip?'ESP32 IP: '+s.ip:'Connecting or check Wi-Fi details';}catch(e){}},1000)</script>");
    });
    http.on("/setup/status", HTTP_GET, [] {
        if (!onSetupInterface()) { http.send(403); return; }
        String ip = WiFi.status() == WL_CONNECTED ? WiFi.localIP().toString() : "";
        http.sendHeader("Cache-Control", "no-store");
        http.send(200, "application/json", "{\"ip\":\"" + ip + "\"}");
    });
    http.on("/sccs/challenge", HTTP_GET, [] {
        StaticJsonDocument<128> d; d["boot"] = boot; d["counter"] = counter;
        String body; serializeJson(d, body);
        http.sendHeader("Cache-Control", "no-store"); http.send(200, "application/json", body);
    });
    http.on("/sccs/state", HTTP_GET, [] {
        uint32_t n;
        if (!authorize("GET", "/sccs/state", "", n)) { http.send(403); return; }
        StaticJsonDocument<384> d; fillCabinetTelemetry(d);
        String body; serializeJson(d, body); signedReply(n, 200, body);
    });
    http.on("/sccs/command", HTTP_POST, [] {
        String input = http.arg("plain"); uint32_t n;
        if (input.length() > 256 || !authorize("POST", "/sccs/command", input, n)) {
            http.send(403); return;
        }
        StaticJsonDocument<192> d;
        if (deserializeJson(d, input)) { signedReply(n, 400, "{\"result\":\"invalid_command\"}"); return; }
        const char* action = d["action"] | "";
        const char* result = executeCabinetCommand(action, d["grams"] | 0.0f);
        StaticJsonDocument<96> reply; reply["result"] = result;
        String body; serializeJson(reply, body); signedReply(n, 200, body);
    });
}
}

void beginLan() {
    if (strlen(SCCS_LAN_KEY) != 64) {
        Serial.println("LAN demo disabled: run setup-cabinet-network.ps1 first."); return;
    }
    WiFi.mode(WIFI_STA);
    WiFi.setAutoReconnect(true);
    char id[33];
    snprintf(id, sizeof(id), "%08lx%08lx%08lx%08lx",
        (unsigned long)esp_random(), (unsigned long)esp_random(),
        (unsigned long)esp_random(), (unsigned long)esp_random());
    boot = id;
    WiFi.begin(); // Reuse credentials provisioned through the setup AP.
    const char* headers[] = {"X-SCCS-Boot", "X-SCCS-Counter", "X-SCCS-MAC"};
    http.collectHeaders(headers, 3);
    setupRoutes(); http.begin();
    started = true; startAt = millis();
}

void pollLan() {
    if (!started) return;
    unsigned long now = millis();
    if (WiFi.status() == WL_CONNECTED) {
        if (!connectedAt) {
            connectedAt = now;
            Serial.print("SCCS LAN IP: "); Serial.println(WiFi.localIP());
            MDNS.begin("sccs-cabinet-001");
        }
        if (ap && now - connectedAt > 60000) {
            WiFi.softAPdisconnect(true); WiFi.mode(WIFI_STA); ap = false;
        }
    } else {
        connectedAt = 0;
        if (!ap && now - startAt > 15000) {
            String password = mac("sccs-ap-setup").substring(0, 16);
            WiFi.mode(WIFI_AP_STA);
            ap = WiFi.softAP("SCCS-Cabinet-Setup", password.c_str());
        }
        if (now - lastRetry > 15000) { lastRetry = now; WiFi.reconnect(); }
    }
    http.handleClient();
}

bool provisionLan(const char* line) {
    if (strncmp(line, "SCCS_WIFI ", 10) != 0) return false;
    StaticJsonDocument<384> d;
    if (!started || deserializeJson(d, line + 10)) {
        Serial.println("SCCS_WIFI_ERROR"); return true;
    }
    const char* ssid = d["ssid"] | "";
    const char* password = d["password"] | "";
    size_t ssidLen = strlen(ssid), passwordLen = strlen(password);
    if (!ssidLen || ssidLen > 32 || (passwordLen && (passwordLen < 8 || passwordLen > 63))) {
        Serial.println("SCCS_WIFI_ERROR"); return true;
    }
    wifi_config_t config{};
    memcpy(config.sta.ssid, ssid, ssidLen);
    memcpy(config.sta.password, password, passwordLen);
    esp_wifi_disconnect();
    esp_err_t result = esp_wifi_set_storage(WIFI_STORAGE_FLASH);
    if (result == ESP_OK) result = esp_wifi_set_config(WIFI_IF_STA, &config);
    if (result == ESP_OK) result = esp_wifi_connect();
    if (result == ESP_OK) connectedAt = 0;
    Serial.println(result == ESP_OK ? "SCCS_WIFI_SAVED" : "SCCS_WIFI_ERROR");
    return true;
}
#else
void beginLan() {}
void pollLan() {}
bool provisionLan(const char*) { return false; }
#endif
