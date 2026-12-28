#pragma once
#include <stdint.h>
#include <string.h>

struct DeviceCommand {
    char cabinet[48]{}, session[64]{}, request[64]{}, action[12]{};
    uint32_t sequence = 0, issuedAt = 0, expiresAt = 0;
};

// Returns a rejection reason, or nullptr when the command may be applied.
inline const char* validateCommand(const DeviceCommand& c, const char* cabinet,
                                  int64_t now, uint32_t lastSequence) {
    if (!c.cabinet[0] || strcmp(c.cabinet, cabinet) != 0) return "wrong_cabinet";
    if (!c.session[0] || !c.request[0]) return "missing_id";
    if (strcmp(c.action, "UNLOCK") && strcmp(c.action, "LOCK")) return "invalid_action";
    if (now < 1700000000LL) return "clock_unsynced";
    if (!c.issuedAt || c.expiresAt <= c.issuedAt ||
        c.expiresAt - c.issuedAt > 30 || c.issuedAt > now + 2 ||
        c.expiresAt <= now) return "invalid_time";
    if (!c.sequence || c.sequence <= lastSequence) return "replay";
    return nullptr;
}
