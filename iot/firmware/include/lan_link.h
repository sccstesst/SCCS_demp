#pragma once
#include <ArduinoJson.h>

void beginLan();
void pollLan();
// Implemented alongside the serial command handler.
void fillCabinetTelemetry(JsonDocument& doc);
const char* executeCabinetCommand(const char* action, float grams);
