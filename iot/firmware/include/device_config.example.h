#pragma once
// Copy to device_config.h. Never commit credentials.
#define SCCS_WIFI_SSID ""
#define SCCS_WIFI_PASSWORD ""
// TLS broker URI and trusted CA in PEM format. Empty disables MQTT.
#define SCCS_MQTT_URI ""
#define SCCS_MQTT_CA ""
#define SCCS_MQTT_USER ""
#define SCCS_MQTT_PASSWORD ""
#define SCCS_CABINET_ID "cabinet-001"
// Verify relay input polarity and 3.3 V compatibility on the actual module.
// Enable only after checking the wiring. LOW = active-low, HIGH = active-high.
#define SCCS_RELAY_ENABLED 0
#define SCCS_RELAY_ACTIVE_LEVEL LOW
// Verify reed continuity with the door closed.
#define SCCS_REED_CLOSED_LEVEL LOW
