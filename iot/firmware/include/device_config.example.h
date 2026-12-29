#pragma once
// Optional MQTT configuration. Copy to device_config.h; never commit secrets.
#define SCCS_WIFI_SSID ""
#define SCCS_WIFI_PASSWORD ""
#define SCCS_MQTT_URI ""
#define SCCS_MQTT_CA ""
#define SCCS_MQTT_USER ""
#define SCCS_MQTT_PASSWORD ""
#define SCCS_CABINET_ID "cabinet-001"
// Enable only after checking the relay input polarity and 3.3 V compatibility.
#ifndef SCCS_RELAY_ENABLED
#define SCCS_RELAY_ENABLED 0
#endif
#ifndef SCCS_RELAY_ACTIVE_LEVEL
#define SCCS_RELAY_ACTIVE_LEVEL LOW
#endif
#ifndef SCCS_OLED_ENABLED
#define SCCS_OLED_ENABLED 0
#endif
