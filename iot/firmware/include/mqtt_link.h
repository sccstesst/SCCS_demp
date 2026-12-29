#pragma once
#include "command_guard.h"
void beginMqtt();
bool nextCommand(DeviceCommand& cmd);
void mqttAck(const DeviceCommand& cmd, const char* result);
void mqttWeight(const char* tray, long raw, bool calibrated, float grams);
void mqttHeartbeat(const char* door, bool calibratedA, bool calibratedB, bool relayActive);

void mqttSetSession(const char* session);
