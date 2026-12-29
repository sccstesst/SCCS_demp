#include <Arduino.h>
#include <Wire.h>
#include <Adafruit_SSD1306.h>
#include <ArduinoJson.h>
#include <HX711.h>
#include <Preferences.h>
#include <cmath>
#include <time.h>
#include <esp_timer.h>
#include "pins.h"
#include "device_config_defaults.h"
#include "mqtt_link.h"
#include "command_guard.h"
#include "lan_link.h"

namespace {
HX711 scale;
Preferences prefs;
Adafruit_SSD1306 oled(128, 64, &Wire, -1);
bool storageReady = false, displayReady = false, calibrated = false;
bool pulseActive = false, hasReading = false;
long zeroRaw = 0, rawValue = 0;
long rawSamples[5]{};
uint8_t rawSampleCount = 0, rawSampleIndex = 0;
float countsPerGram = 0, grams = 0;
unsigned long pulseStarted = 0, lastRead = 0, lastReport = 0, lastHeartbeat = 0, lastSample = 0;
uint32_t lastSequence = 0;
char activeSession[64]{};
constexpr unsigned long pulseMs = 3000;
constexpr unsigned long tareDebounceMs = 40;
int tareButtonLastReading = HIGH, tareButtonStableReading = HIGH;
unsigned long tareButtonChangedAt = 0;

#if SCCS_RELAY_ENABLED
esp_timer_handle_t relayTimer = nullptr;
void relayCutoff(void*) {
    digitalWrite(pins::relay, SCCS_RELAY_ACTIVE_LEVEL == HIGH ? LOW : HIGH);
}
#endif


void stopRelay() {
#if SCCS_RELAY_ENABLED
    if (relayTimer) esp_timer_stop(relayTimer);
    digitalWrite(pins::relay, SCCS_RELAY_ACTIVE_LEVEL == HIGH ? LOW : HIGH);
#endif
    pulseActive = false;
}

const char* startPulse() {
#if !SCCS_RELAY_ENABLED
    return "relay_disabled";
#else
    if (pulseActive) return "busy";
    // Independent cutoff also runs if a network request stalls the main loop.
    if (!relayTimer || esp_timer_start_once(relayTimer, pulseMs * 1000) != ESP_OK)
        return "timer_error";
    digitalWrite(pins::relay, SCCS_RELAY_ACTIVE_LEVEL);
    pulseStarted = millis();
    pulseActive = true;
    return "pulse_started";
#endif
}

void serialAck(const char* id, const char* result) {
    StaticJsonDocument<192> doc;
    doc["type"] = "ack"; doc["requestId"] = id; doc["result"] = result;
    Serial.print("SCCS_JSON "); serializeJson(doc, Serial); Serial.println();
}

bool recentSample() {
    return hasReading && millis() - lastSample < 2000;
}

long filteredRaw(long sample) {
    rawSamples[rawSampleIndex] = sample;
    rawSampleIndex = (rawSampleIndex + 1) % 5;
    if (rawSampleCount < 5) ++rawSampleCount;
    long ordered[5];
    for (uint8_t i = 0; i < rawSampleCount; ++i) ordered[i] = rawSamples[i];
    for (uint8_t i = 1; i < rawSampleCount; ++i) {
        long value = ordered[i];
        int8_t j = static_cast<int8_t>(i) - 1;
        while (j >= 0 && ordered[j] > value) {
            ordered[j + 1] = ordered[j];
            --j;
        }
        ordered[j + 1] = value;
    }
    return ordered[rawSampleCount / 2];
}

const char* tare() {
    // Use the most recent sample already read by the loop.
    if (!storageReady) return "storage_error";
    if (!recentSample()) return "scale_unavailable";
    const long newZero = rawValue;
    if (!prefs.putLong("zero", newZero) || !prefs.putBool("zero-ok", true)) return "storage_error";
    zeroRaw = newZero;
    calibrated = std::isfinite(countsPerGram) && countsPerGram != 0;
    grams = 0;
    return "ok";
}

const char* calibrate(float mass) {
    if (!storageReady) return "storage_error";
    if (!recentSample()) return "scale_unavailable";
    if (!prefs.getBool("zero-ok", false)) return "tare_required";
    if (!std::isfinite(mass) || mass < 1 || mass > 5000) return "invalid_mass";
    float factor = static_cast<float>(rawValue - zeroRaw) / mass;
    if (!std::isfinite(factor) || std::fabs(factor) < 0.001f) return "no_weight_change";
    if (!prefs.putFloat("factor", factor)) return "storage_error";
    countsPerGram = factor; calibrated = true;
    grams = (rawValue - zeroRaw) / countsPerGram;
    return "ok";
}

bool validId(const char* id) {
    if (!id || !*id || strlen(id) > 48) return false;
    for (const char* p = id; *p; ++p)
        if (!((*p >= 'a' && *p <= 'z') || (*p >= 'A' && *p <= 'Z') ||
              (*p >= '0' && *p <= '9') || *p == '-')) return false;
    return true;
}

void handleSerial(char* line) {
    // USB is a local, trusted development interface. Only fixed commands are accepted.
    if (strncmp(line, "SCCS_CMD ", 9) != 0) return;
    char* save = nullptr;
    char* action = strtok_r(line + 9, " ", &save);
    char* id = strtok_r(nullptr, " ", &save);
    char* arg = strtok_r(nullptr, " ", &save);
    if (!action || !validId(id) || strtok_r(nullptr, " ", &save)) return;
    const char* result = "invalid_command";
    if (!strcmp(action, "OPEN") && !arg) {
        result = activeSession[0] ? "busy" : startPulse();
    } else if (!strcmp(action, "TARE") && !arg) {
        result = tare();
    } else if (!strcmp(action, "CAL") && arg) {
        char* end = nullptr;
        float mass = strtof(arg, &end);
        result = end && end != arg && *end == 0 ? calibrate(mass) : "invalid_mass";
    }
    serialAck(id, result);
}

void fillTelemetry(JsonDocument& doc) {
    doc["type"] = "telemetry";
    doc["firmware"] = "sccs-single-scale-v1";
    doc["connected"] = hasReading;
    doc["calibrated"] = calibrated && hasReading;
    doc["relayEnabled"] = static_cast<bool>(SCCS_RELAY_ENABLED);
    doc["pulseActive"] = pulseActive;
    if (hasReading) doc["raw"] = rawValue; else doc["raw"] = nullptr;
    if (calibrated && hasReading) doc["grams"] = grams; else doc["grams"] = nullptr;
}

void report() {
    StaticJsonDocument<384> doc;
    fillTelemetry(doc);
    Serial.print("SCCS_JSON "); serializeJson(doc, Serial); Serial.println();
    if (displayReady) {
        oled.clearDisplay(); oled.setTextSize(2); oled.setTextColor(SSD1306_WHITE);
        oled.setCursor(0, 16);
        if (calibrated && hasReading) oled.printf("%.1f g", grams);
        else oled.print("No cal");
        oled.display();
    }
}

void pollTareButton() {
    const int reading = digitalRead(pins::tareButton);
    const unsigned long now = millis();
    if (reading != tareButtonLastReading) {
        tareButtonLastReading = reading;
        tareButtonChangedAt = now;
    }
    if (now - tareButtonChangedAt >= tareDebounceMs &&
        reading != tareButtonStableReading) {
        tareButtonStableReading = reading;
        if (tareButtonStableReading == LOW) {
            const char* result = tare();
            Serial.print("SCCS_TARE_BUTTON ");
            Serial.println(result);
        }
    }
}

void processMqtt(const DeviceCommand& cmd) {
    const char* error = validateCommand(cmd, SCCS_CABINET_ID, time(nullptr), lastSequence);
    if (error) { mqttAck(cmd, error); return; }
#if !SCCS_RELAY_ENABLED
    mqttAck(cmd, "relay_disabled");
#else
    if (!strcmp(cmd.action, "LOCK") && activeSession[0] && strcmp(cmd.session, activeSession)) {
        mqttAck(cmd, "wrong_session"); return;
    }
    if (!storageReady || !prefs.putUInt("last-seq", cmd.sequence)) { mqttAck(cmd, "storage_error"); return; }
    lastSequence = cmd.sequence;
    if (!strcmp(cmd.action, "UNLOCK")) {
        if (activeSession[0]) { mqttAck(cmd, "busy"); return; }
        const char* result = startPulse();
        if (!strcmp(result, "pulse_started")) {
            strcpy(activeSession, cmd.session); mqttSetSession(activeSession);
        }
        mqttAck(cmd, result);
    } else {
        stopRelay(); activeSession[0] = 0; mqttSetSession(nullptr); mqttAck(cmd, "relay_off");
    }
#endif
}
}

void fillCabinetTelemetry(JsonDocument& doc) { fillTelemetry(doc); }

const char* executeCabinetCommand(const char* action, float mass) {
    if (!strcmp(action, "TARE")) return tare();
    if (!strcmp(action, "CAL")) return calibrate(mass);
    if (!strcmp(action, "OPEN")) return activeSession[0] ? "busy" : startPulse();
    return "invalid_command";
}

void setup() {
    Serial.begin(115200);
    pinMode(pins::tareButton, INPUT_PULLUP);
    tareButtonLastReading = tareButtonStableReading = digitalRead(pins::tareButton);
    tareButtonChangedAt = millis();
#if SCCS_RELAY_ENABLED
    digitalWrite(pins::relay, SCCS_RELAY_ACTIVE_LEVEL == HIGH ? LOW : HIGH);
    pinMode(pins::relay, OUTPUT);
    esp_timer_create_args_t timerArgs{};
    timerArgs.callback = relayCutoff;
    timerArgs.name = "relay-cutoff";
    esp_timer_create(&timerArgs, &relayTimer);
#endif
    stopRelay();
    storageReady = prefs.begin("sccs-iot", false);
    if (storageReady) {
        zeroRaw = prefs.getLong("zero", 0);
        countsPerGram = prefs.getFloat("factor", 0);
        calibrated = prefs.getBool("zero-ok", false) && std::isfinite(countsPerGram) && countsPerGram != 0;
        lastSequence = prefs.getUInt("last-seq", 0);
    }
    scale.begin(pins::hxData, pins::hxClock);
#if SCCS_OLED_ENABLED
    Wire.begin(pins::oledSda, pins::oledScl);
    displayReady = oled.begin(SSD1306_SWITCHCAPVCC, 0x3C, false, false);
#endif
    beginMqtt();
    beginLan();
}

void loop() {
    static char line[256];
    static size_t length = 0;
    static bool overflow = false;
    while (Serial.available()) {
        char c = Serial.read();
        if (c == '\n' || c == '\r') {
            if (!overflow && length) { line[length] = 0; if (!provisionLan(line)) handleSerial(line); }
            length = 0; overflow = false;
        } else if (length < sizeof(line) - 1) line[length++] = c;
        else overflow = true;
    }
    if (pulseActive && millis() - pulseStarted >= pulseMs) stopRelay();
    pollLan();
    DeviceCommand cmd{};
    while (nextCommand(cmd)) processMqtt(cmd);
    if (scale.is_ready() && millis() - lastRead >= 150) {
        rawValue = filteredRaw(scale.read()); lastRead = lastSample = millis();
        hasReading = true;
        if (calibrated) grams = (rawValue - zeroRaw) / countsPerGram;
    }
    pollTareButton();
    if (millis() - lastSample > 2000) hasReading = false;
    if (millis() - lastReport >= 750) {
        lastReport = millis(); report();
        if (hasReading) mqttWeight("A", rawValue, calibrated, grams);
    }
    if (millis() - lastHeartbeat >= 5000) {
        lastHeartbeat = millis(); mqttHeartbeat("UNKNOWN", calibrated && hasReading, false, pulseActive);
    }
    delay(5);
}
