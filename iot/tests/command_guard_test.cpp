#include <cassert>
#include "../firmware/include/command_guard.h"

int main() {
    DeviceCommand c{};
    strcpy(c.cabinet, "cabinet-001");
    strcpy(c.session, "session-1");
    strcpy(c.request, "request-1");
    strcpy(c.action, "UNLOCK");
    c.sequence = 2; c.issuedAt = 1800000000; c.expiresAt = 1800000020;
    assert(validateCommand(c, "cabinet-001", 1800000005, 1) == nullptr);
    assert(strcmp(validateCommand(c, "cabinet-002", 1800000005, 1), "wrong_cabinet") == 0);
    assert(strcmp(validateCommand(c, "cabinet-001", 0, 1), "clock_unsynced") == 0);
    assert(strcmp(validateCommand(c, "cabinet-001", 1800000020, 1), "invalid_time") == 0);
    assert(strcmp(validateCommand(c, "cabinet-001", 1800000005, 2), "replay") == 0);
    c.expiresAt = 1800000040;
    assert(strcmp(validateCommand(c, "cabinet-001", 1800000005, 1), "invalid_time") == 0);
    c.expiresAt = 1800000020;
    strcpy(c.action, "OTHER");
    assert(strcmp(validateCommand(c, "cabinet-001", 1800000005, 1), "invalid_action") == 0);
}
