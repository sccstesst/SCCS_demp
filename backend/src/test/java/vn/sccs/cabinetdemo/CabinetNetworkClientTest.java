package vn.sccs.cabinetdemo;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CabinetNetworkClientTest {
    @Test void acceptsOnlyPrivateIpv4Addresses() {
        assertTrue(CabinetNetworkClient.privateIpv4("192.168.1.42"));
        assertTrue(CabinetNetworkClient.privateIpv4("10.0.0.8"));
        assertTrue(CabinetNetworkClient.privateIpv4("172.16.0.1"));
        assertFalse(CabinetNetworkClient.privateIpv4("172.32.0.1"));
        assertFalse(CabinetNetworkClient.privateIpv4("127.0.0.1"));
        assertFalse(CabinetNetworkClient.privateIpv4("192.168.1.999"));
        assertFalse(CabinetNetworkClient.privateIpv4("192.168.01.2"));
        assertFalse(CabinetNetworkClient.privateIpv4("example.com"));
        assertFalse(CabinetNetworkClient.privateIpv4(null));
    }
}
