#include <Arduino.h>
#include <WiFi.h>
#include <ArduinoJson.h>
#include <mqtt_client.h>
#include <atomic>
#include <time.h>
#include <sys/time.h>
#include <esp_system.h>
#include "device_config_defaults.h"
#include "mqtt_link.h"

namespace {
esp_mqtt_client_handle_t client = nullptr;
std::atomic<bool> connected{false};
QueueHandle_t commands = nullptr;
char base[96], commandTopic[112], statusTopic[112];
char sessionId[64]{};
uint32_t bootId = 0, eventSequence = 0;

void publish(const char* suffix, JsonDocument& doc, bool retained = false, int qos = 0) {
    if (!client || !connected) return;
    char topic[128], payload[512];
    int n = snprintf(topic, sizeof(topic), "%s/%s", base, suffix);
    if (n < 0 || n >= static_cast<int>(sizeof(topic)) || measureJson(doc) >= sizeof(payload)) return;
    serializeJson(doc, payload, sizeof(payload));
    esp_mqtt_client_enqueue(client, topic, payload, 0, qos, retained, true);
}

template<size_t N>
bool copyField(char (&out)[N], JsonVariantConst v) {
    const char* s = v.as<const char*>();
    if (!s || !*s || strlen(s) >= N) return false;
    memcpy(out, s, strlen(s) + 1);
    return true;
}

void onEvent(void*, esp_event_base_t, int32_t id, void* data) {
    auto e = static_cast<esp_mqtt_event_handle_t>(data);
    if (id == MQTT_EVENT_CONNECTED) {
        connected = true;
        esp_mqtt_client_subscribe(client, commandTopic, 1);
        esp_mqtt_client_enqueue(client, statusTopic, "{\"online\":true}", 0, 1, true, true);
    } else if (id == MQTT_EVENT_DISCONNECTED) {
        connected = false;
    } else if (id == MQTT_EVENT_DATA) {
        // Never execute retained, partial or oversized commands.
        if (e->retain || e->current_data_offset != 0 || e->data_len != e->total_data_len ||
            e->data_len > 511 || e->topic_len != strlen(commandTopic) ||
            memcmp(e->topic, commandTopic, e->topic_len)) return;
        StaticJsonDocument<768> doc;
        if (deserializeJson(doc, e->data, e->data_len)) return;
        DeviceCommand c{};
        if (!copyField(c.cabinet, doc["cabinetId"]) ||
            !copyField(c.session, doc["sessionId"]) ||
            !copyField(c.request, doc["requestId"]) ||
            !copyField(c.action, doc["action"]) ||
            !doc["sequence"].is<uint32_t>() || !doc["issuedAt"].is<uint32_t>() ||
            !doc["expiresAt"].is<uint32_t>()) return;
        c.sequence = doc["sequence"]; c.issuedAt = doc["issuedAt"]; c.expiresAt = doc["expiresAt"];
        if (commands) xQueueSend(commands, &c, 0);
    }
}
}

void beginMqtt() {
    if (!SCCS_WIFI_SSID[0] || !SCCS_MQTT_URI[0] || !SCCS_MQTT_CA[0]) {
        Serial.println("MQTT disabled: configure device_config.h with TLS broker and CA.");
        return;
    }
    if (strncmp(SCCS_MQTT_URI, "mqtts://", 8) != 0) {
        Serial.println("MQTT disabled: mqtts:// required.");
        return;
    }
    if (!SCCS_CABINET_ID[0] || strlen(SCCS_CABINET_ID) >= sizeof(DeviceCommand::cabinet) ||
        strpbrk(SCCS_CABINET_ID, "/+#")) {
        Serial.println("Invalid cabinet ID."); return;
    }
    int n = snprintf(base, sizeof(base), "sccs/cabinets/%s", SCCS_CABINET_ID);
    if (n < 0 || n >= static_cast<int>(sizeof(base))) return;
    snprintf(commandTopic, sizeof(commandTopic), "%s/command", base);
    snprintf(statusTopic, sizeof(statusTopic), "%s/status", base);
    commands = xQueueCreate(8, sizeof(DeviceCommand));
    if (!commands) return;
    configTime(0, 0, "pool.ntp.org", "time.nist.gov");
    WiFi.mode(WIFI_STA);
    WiFi.setAutoReconnect(true);
    WiFi.begin(SCCS_WIFI_SSID, SCCS_WIFI_PASSWORD);
    esp_mqtt_client_config_t config{};
    config.uri = SCCS_MQTT_URI;
    config.cert_pem = SCCS_MQTT_CA;
    config.username = SCCS_MQTT_USER;
    config.password = SCCS_MQTT_PASSWORD;
    config.client_id = SCCS_CABINET_ID;
    config.lwt_topic = statusTopic;
    config.lwt_msg = "{\"online\":false}";
    config.lwt_qos = 1;
    config.lwt_retain = 1;
    config.keepalive = 15;
    client = esp_mqtt_client_init(&config);
    if (!client) return;
    esp_mqtt_client_register_event(client, MQTT_EVENT_ANY, onEvent, nullptr);
    esp_mqtt_client_start(client);
}

bool nextCommand(DeviceCommand& cmd) {
    return commands && xQueueReceive(commands, &cmd, 0) == pdTRUE;
}

void mqttAck(const DeviceCommand& c, const char* result) {
    StaticJsonDocument<384> d;
    d["cabinetId"] = SCCS_CABINET_ID; d["sessionId"] = c.session;
    d["requestId"] = c.request; d["sequence"] = c.sequence; d["result"] = result;
    publish("ack", d, false, 1);
}

void mqttSetSession(const char* session) {
    if (!session) { sessionId[0] = 0; return; }
    snprintf(sessionId, sizeof(sessionId), "%s", session);
}

void mqttWeight(const char* tray, long raw, bool calibrated, float grams) {
    StaticJsonDocument<256> d;
    d["cabinetId"] = SCCS_CABINET_ID; d["trayId"] = tray;
    if (!bootId) bootId = esp_random();
    char eventId[80];
    snprintf(eventId, sizeof(eventId), "%s-%08lx-%lu", SCCS_CABINET_ID,
             static_cast<unsigned long>(bootId), static_cast<unsigned long>(++eventSequence));
    d["eventId"] = eventId;
    if (sessionId[0]) d["sessionId"] = sessionId; else d["sessionId"] = nullptr;
    timeval tv{}; gettimeofday(&tv, nullptr);
    if (tv.tv_sec >= 1700000000) d["timestampMs"] = static_cast<int64_t>(tv.tv_sec) * 1000 + tv.tv_usec / 1000;
    else d["timestampMs"] = nullptr;
    d["raw"] = raw; d["calibrated"] = calibrated;
    if (calibrated) d["grams"] = grams; else d["grams"] = nullptr;
    char suffix[24]; snprintf(suffix, sizeof(suffix), "weight/%s", tray);
    publish(suffix, d);
}

void mqttHeartbeat(bool closed, bool a, bool b, bool pulse) {
    StaticJsonDocument<256> d;
    d["cabinetId"] = SCCS_CABINET_ID; d["online"] = true;
    d["door"] = closed ? "CLOSED" : "OPEN";
    d["relayPulseActive"] = pulse;
    d["trayACalibrated"] = a; d["trayBCalibrated"] = b;
    auto now = time(nullptr);
    if (now >= 1700000000) d["timestamp"] = static_cast<int64_t>(now); else d["timestamp"] = nullptr;
    publish("status", d, true, 1);
}
