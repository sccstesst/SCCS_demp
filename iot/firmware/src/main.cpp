#include <Arduino.h>
#include <Wire.h>
#include <Adafruit_SSD1306.h>
#include <Preferences.h>
#include <HX711.h>
#include <cmath>
#include "pins.h"
#include "device_config_defaults.h"
#include "mqtt_link.h"
#include "command_guard.h"

namespace {
HX711 scales[2];
Preferences prefs;
Adafruit_SSD1306 oled(128, 64, &Wire, -1);
bool displayReady = false, storageReady = false;
struct Calibration { long zero = 0; float countsPerGram = 0; bool valid = false; };
Calibration calibration[2];
float grams[2] = {0, 0};
bool measured[2] = {false, false};
unsigned long lastRead = 0, lastHeartbeat = 0, pulseStarted = 0;
bool pulseActive = false;
bool doorClosed = false;
uint32_t lastSequence = 0;
char activeSession[64]{};
constexpr unsigned long pulseMs = 3000;

void stopRelay() {
#if SCCS_RELAY_ENABLED
    digitalWrite(pins::relay, SCCS_RELAY_ACTIVE_LEVEL == HIGH ? LOW : HIGH);
#endif
    pulseActive = false;
}

void tare(int channel) {
    if (!storageReady || !scales[channel].is_ready()) return;
    long raw = scales[channel].read();
    calibration[channel].zero = raw;
    prefs.putLong(channel == 0 ? "zero-a" : "zero-b", raw);
    prefs.putBool(channel == 0 ? "zero-ok-a" : "zero-ok-b", true);
    calibration[channel].valid = calibration[channel].countsPerGram != 0;
    measured[channel] = false;
    Serial.printf("Tare %c saved\n", 'A' + channel);
}

void calibrate(int channel, float mass) {
    if (!storageReady || !std::isfinite(mass) || mass < 1 || mass > 5000 ||
        !prefs.getBool(channel == 0 ? "zero-ok-a" : "zero-ok-b", false) ||
        !scales[channel].is_ready()) {
        Serial.println("Tare first; use CAL A 500 or CAL B 500 (grams).");
        return;
    }
    long raw = scales[channel].read();
    float factor = static_cast<float>(raw - calibration[channel].zero) / mass;
    if (!std::isfinite(factor) || std::fabs(factor) < 0.001f) return;
    calibration[channel].countsPerGram = factor;
    calibration[channel].valid = true;
    prefs.putFloat(channel == 0 ? "factor-a" : "factor-b", factor);
    Serial.printf("Calibration %c saved\n", 'A' + channel);
}

void serialCommand(String line) {
    line.trim();
    if (line == "TARE A") tare(0);
    else if (line == "TARE B") tare(1);
    else if (line == "TARE") { tare(0); tare(1); }
    else if (line.startsWith("CAL A ")) calibrate(0, line.substring(6).toFloat());
    else if (line.startsWith("CAL B ")) calibrate(1, line.substring(6).toFloat());
    else Serial.println("Commands: TARE, TARE A, TARE B, CAL A <grams>, CAL B <grams>");
}

void sample() {
    for (int i = 0; i < 2; ++i) {
        measured[i] = false;
        if (!scales[i].is_ready()) continue;
        long raw = scales[i].read();
        if (calibration[i].valid) {
            grams[i] = (raw - calibration[i].zero) / calibration[i].countsPerGram;
            measured[i] = std::isfinite(grams[i]);
        }
        mqttWeight(i == 0 ? "A" : "B", raw, measured[i], grams[i]);
    }
    if (displayReady) {
        oled.clearDisplay(); oled.setTextSize(1); oled.setTextColor(SSD1306_WHITE);
        oled.setCursor(0, 0);
        for (int i = 0; i < 2; ++i) {
            oled.printf("Tray %c: ", 'A' + i);
            if (measured[i]) oled.printf("%.1f g\n", grams[i]);
            else oled.println("not calibrated");
        }
        oled.printf("Door: %s", doorClosed ? "closed" : "open");
        oled.display();
    }
}

void processCommand(const DeviceCommand& cmd) {
    const char* result = validateCommand(cmd, SCCS_CABINET_ID, time(nullptr), lastSequence);
    if (result) { mqttAck(cmd, result); return; }
#if !SCCS_RELAY_ENABLED
    mqttAck(cmd, "relay_disabled");
    return;
#else
    if (cmd.action[0] == 'L' && activeSession[0] && strcmp(cmd.session, activeSession)) {
        mqttAck(cmd, "wrong_session"); return;
    }
    // Persist before actuation so replay after a reboot cannot repeat a pulse.
    if (!storageReady || prefs.putUInt("last-seq", cmd.sequence) == 0) {
        mqttAck(cmd, "storage_error"); return;
    }
    lastSequence = cmd.sequence;
    if (strcmp(cmd.action, "UNLOCK") == 0) {
        if (pulseActive || activeSession[0]) { mqttAck(cmd, "session_busy"); return; }
        strcpy(activeSession, cmd.session);
        mqttSetSession(activeSession);
        digitalWrite(pins::relay, SCCS_RELAY_ACTIVE_LEVEL);
        pulseStarted = millis(); pulseActive = true;
        mqttAck(cmd, "pulse_started");
    } else {
        stopRelay(); activeSession[0] = 0; mqttSetSession(nullptr);
        mqttAck(cmd, "relay_off");
    }
#endif
}
}

void setup() {
    Serial.begin(115200);
#if SCCS_RELAY_ENABLED
    digitalWrite(pins::relay, SCCS_RELAY_ACTIVE_LEVEL == HIGH ? LOW : HIGH);
    pinMode(pins::relay, OUTPUT);
#endif
    stopRelay();
    pinMode(pins::reed, INPUT_PULLUP);
    pinMode(pins::tare, INPUT_PULLUP);
    storageReady = prefs.begin("sccs-iot", false);
    if (storageReady) {
        lastSequence = prefs.getUInt("last-seq", 0);
        for (int i = 0; i < 2; ++i) {
            calibration[i].zero = prefs.getLong(i == 0 ? "zero-a" : "zero-b", 0);
            calibration[i].countsPerGram = prefs.getFloat(i == 0 ? "factor-a" : "factor-b", 0);
            calibration[i].valid = prefs.getBool(i == 0 ? "zero-ok-a" : "zero-ok-b", false)
                && std::isfinite(calibration[i].countsPerGram) && calibration[i].countsPerGram != 0;
        }
    }
    scales[0].begin(pins::hxAData, pins::hxAClock);
    scales[1].begin(pins::hxBData, pins::hxBClock);
    Wire.begin(pins::oledSda, pins::oledScl);
    for (uint8_t addr : {0x3C, 0x3D}) {
        Wire.beginTransmission(addr);
        if (Wire.endTransmission() == 0 && oled.begin(SSD1306_SWITCHCAPVCC, addr, false, false)) {
            displayReady = true; break;
        }
    }
    beginMqtt();
    Serial.println("SCCS-29 ready. Serial: TARE A/B, CAL A/B <grams>.");
}

void loop() {
    static String line;
    static bool overflow = false;
    while (Serial.available()) {
        char c = Serial.read();
        if (c == '\n' || c == '\r') {
            if (!overflow && line.length()) serialCommand(line);
            line = ""; overflow = false;
        } else if (line.length() < 64) line += c;
        else overflow = true;
    }
    static bool lastButton = HIGH, stableButton = HIGH;
    static unsigned long changed = 0;
    bool button = digitalRead(pins::tare);
    if (button != lastButton) { lastButton = button; changed = millis(); }
    if (button != stableButton && millis() - changed >= 40) {
        stableButton = button;
        if (button == LOW) { tare(0); tare(1); }
    }
    doorClosed = digitalRead(pins::reed) == SCCS_REED_CLOSED_LEVEL;
    if (pulseActive && millis() - pulseStarted >= pulseMs) stopRelay();
    DeviceCommand cmd{};
    while (nextCommand(cmd)) processCommand(cmd);
    if (millis() - lastRead >= 600) { lastRead = millis(); sample(); }
    if (millis() - lastHeartbeat >= 5000) {
        lastHeartbeat = millis(); mqttHeartbeat(doorClosed, measured[0], measured[1], pulseActive);
    }
    delay(5);
}
