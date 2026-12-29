#pragma once
#include <ArduinoJson.h>

void beginLan();
void pollLan();
// Trusted USB-only provisioning. Returns true when the line was a Wi-Fi command.
bool provisionLan(const char* line);
// Implemented alongside the serial command handler.
void fillCabinetTelemetry(JsonDocument& doc);
const char* executeCabinetCommand(const char* action, float grams);
