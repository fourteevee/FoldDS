#include "LanDriver.h"

#include <cstring>

namespace MelonDSAndroid
{

// The network that Net_Slirp expects
constexpr u32 SLIRP_CONSOLE = 0x0A400010;
constexpr u32 SLIRP_GATEWAY = 0x0A400001;
constexpr u32 SLIRP_DNS = 0x0A400002;
constexpr u32 SLIRP_NETMASK = 0xFFFFFF00;

constexpr u8 GATEWAY_MAC[6] = { 0x00, 0xAB, 0x33, 0x28, 0x99, 0x44 };
constexpr u8 BROADCAST_MAC[6] = { 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF };

constexpr int MAX_FRAME_SIZE = 2048;
constexpr int ETHERNET_SIZE = 14;
constexpr int IP_SIZE = 20;
constexpr int UDP_SIZE = 8;
constexpr int ARP_SIZE = 28;
constexpr int DHCP_SIZE = 236;
constexpr int DHCP_OPTIONS_SIZE = 312;

constexpr u16 TYPE_IP = 0x0800;
constexpr u16 TYPE_ARP = 0x0806;
constexpr u8 PROTOCOL_TCP = 6;
constexpr u8 PROTOCOL_UDP = 17;

constexpr u8 DHCP_DISCOVER = 1;
constexpr u8 DHCP_OFFER = 2;
constexpr u8 DHCP_REQUEST = 3;
constexpr u8 DHCP_ACK = 5;
constexpr u8 DHCP_NAK = 6;

static u16 read16(const u8* data) { return data[0] << 8 | data[1]; }
static u32 read32(const u8* data) { return (u32) read16(data) << 16 | read16(data + 2); }
static void write16(u8* data, u16 value) { data[0] = value >> 8; data[1] = value; }
static void write32(u8* data, u32 value) { write16(data, value >> 16); write16(data + 2, value); }

static u16 foldChecksum(u32 sum)
{
    while (sum >> 16)
        sum = (sum & 0xFFFF) + (sum >> 16);
    return sum;
}

/** Changes a checksum as if one of the addresses that it covers had been a different one from the start */
static void updateChecksum(u8* checksum, u32 oldAddress, u32 newAddress)
{
    u32 sum = (u16) ~read16(checksum);
    sum += (u16) ~(oldAddress >> 16);
    sum += (u16) ~oldAddress;
    sum += newAddress >> 16;
    sum += newAddress & 0xFFFF;
    write16(checksum, ~foldChecksum(sum));
}

/** Replaces the source or the destination of a packet. The packet must have a complete IP header */
static void replaceAddress(u8* ip, int len, int addressOffset, u32 newAddress)
{
    u32 oldAddress = read32(&ip[addressOffset]);
    write32(&ip[addressOffset], newAddress);
    updateChecksum(&ip[10], oldAddress, newAddress);

    // The checksums of TCP and UDP cover the addresses too. They are in the first fragment
    if (read16(&ip[6]) & 0x1FFF)
        return;

    int headerSize = (ip[0] & 0xF) * 4;
    u8* content = &ip[headerSize];
    if (ip[9] == PROTOCOL_TCP && len >= headerSize + 18)
    {
        updateChecksum(&content[16], oldAddress, newAddress);
    }
    else if (ip[9] == PROTOCOL_UDP && len >= headerSize + UDP_SIZE && read16(&content[6]) != 0)
    {
        updateChecksum(&content[6], oldAddress, newAddress);
        // 0 would mean that there's no checksum
        if (read16(&content[6]) == 0)
            write16(&content[6], 0xFFFF);
    }
}

static bool hasCompleteIpHeader(const u8* frame, int len)
{
    if (len < ETHERNET_SIZE + IP_SIZE || read16(&frame[12]) != TYPE_IP)
        return false;

    const u8* ip = &frame[ETHERNET_SIZE];
    int headerSize = (ip[0] & 0xF) * 4;
    return (ip[0] >> 4) == 4 && headerSize >= IP_SIZE && len >= ETHERNET_SIZE + headerSize;
}

LanDriver::LanDriver(const Platform::SendPacketCallback& sendToConsole, std::function<LanConfiguration()> getConfiguration) :
    sendToConsole(sendToConsole),
    getConfiguration(std::move(getConfiguration)),
    internet(std::make_unique<Net_Slirp>([this](const u8* frame, int len) { handleInternetFrame(frame, len); }))
{
}

void LanDriver::RecvCheck() noexcept
{
    internet->RecvCheck();
}

int LanDriver::SendPacket(u8* data, int len) noexcept
{
    if (len < ETHERNET_SIZE || len > MAX_FRAME_SIZE)
        return 0;

    if (read16(&data[12]) == TYPE_ARP)
    {
        handleArp(data, len);
        return len;
    }

    if (!hasCompleteIpHeader(data, len) || handleDhcp(data, len))
        return len;

    u8 frame[MAX_FRAME_SIZE];
    memcpy(frame, data, len);
    u8* ip = &frame[ETHERNET_SIZE];
    u32 destination = read32(&ip[16]);
    // The sockets can't send to everyone
    if (destination == 0xFFFFFFFF || (consoleAddress != 0 && configuration.netmask != 0 && destination == (consoleAddress | ~configuration.netmask)))
        return len;

    learnConsole(&frame[6], read32(&ip[12]));
    replaceAddress(ip, len - ETHERNET_SIZE, 12, SLIRP_CONSOLE);
    internet->SendPacket(frame, len);
    return len;
}

/** The console may also have a fixed address, which it doesn't ask for */
void LanDriver::learnConsole(const u8* mac, u32 address)
{
    if (address != 0)
        consoleAddress = address;

    if (memcmp(consoleMac, mac, 6) == 0)
        return;

    memcpy(consoleMac, mac, 6);

    // Announces the console, because nothing would answer if Net_Slirp asked for its address
    u8 frame[ETHERNET_SIZE + ARP_SIZE] = {};
    memcpy(&frame[0], BROADCAST_MAC, 6);
    memcpy(&frame[6], mac, 6);
    write16(&frame[12], TYPE_ARP);
    u8* arp = &frame[ETHERNET_SIZE];
    write16(&arp[0], 1);
    write16(&arp[2], TYPE_IP);
    arp[4] = 6;
    arp[5] = 4;
    write16(&arp[6], 1);
    memcpy(&arp[8], mac, 6);
    write32(&arp[14], SLIRP_CONSOLE);
    write32(&arp[24], SLIRP_CONSOLE);
    internet->SendPacket(frame, sizeof(frame));
}

/** Answers for every other address. All packets go through the phone, even the ones for other devices in its network */
void LanDriver::handleArp(const u8* frame, int len)
{
    const u8* arp = &frame[ETHERNET_SIZE];
    if (len < ETHERNET_SIZE + ARP_SIZE || read16(&arp[6]) != 1)
        return;

    u32 sender = read32(&arp[14]);
    u32 target = read32(&arp[24]);
    // The console checks that nobody else has its address
    if (sender == 0 || target == sender || target == configuration.address)
        return;

    u8 reply[60] = {};
    memcpy(&reply[0], &frame[6], 6);
    memcpy(&reply[6], GATEWAY_MAC, 6);
    write16(&reply[12], TYPE_ARP);
    u8* replyArp = &reply[ETHERNET_SIZE];
    memcpy(replyArp, arp, 6);
    write16(&replyArp[6], 2);
    memcpy(&replyArp[8], GATEWAY_MAC, 6);
    write32(&replyArp[14], target);
    memcpy(&replyArp[18], &arp[8], 6);
    write32(&replyArp[24], sender);
    sendToConsole(reply, sizeof(reply));
}

/** Gives the console its address. Returns false if the packet is something else */
bool LanDriver::handleDhcp(const u8* frame, int len)
{
    const u8* ip = &frame[ETHERNET_SIZE];
    int headerSize = (ip[0] & 0xF) * 4;
    int dhcpStart = ETHERNET_SIZE + headerSize + UDP_SIZE;
    if (ip[9] != PROTOCOL_UDP || len < dhcpStart || read16(&ip[headerSize + 2]) != 67)
        return false;

    const u8* request = &frame[dhcpStart];
    const u8* end = &frame[len];
    if (end - request < DHCP_SIZE + 4 || request[0] != 1)
        return true;

    // Some old clients don't send a type
    u8 type = DHCP_REQUEST;
    u32 requestedAddress = read32(&request[12]);
    for (const u8* option = &request[DHCP_SIZE + 4]; option < end && *option != 0xFF;)
    {
        if (*option == 0)
        {
            option++;
            continue;
        }
        if (end - option < 2 || end - option < 2 + option[1])
            break;
        if (option[0] == 53 && option[1] >= 1)
            type = option[2];
        if (option[0] == 50 && option[1] >= 4)
            requestedAddress = read32(&option[2]);
        option += 2 + option[1];
    }
    if (type != DHCP_DISCOVER && type != DHCP_REQUEST)
        return true;

    if (type == DHCP_DISCOVER || configuration.address == 0)
    {
        // The phone may be in a different network by now
        configuration = getConfiguration();
        if (configuration.address == 0)
        {
            configuration.address = SLIRP_CONSOLE;
            configuration.netmask = SLIRP_NETMASK;
        }
        if (configuration.dns == 0)
            configuration.dns = SLIRP_DNS;

        u32 network = configuration.address & configuration.netmask;
        gateway = configuration.address == SLIRP_CONSOLE ? SLIRP_GATEWAY : network | (configuration.address == (network | 1) ? 2 : 1);
    }

    u8 replyType = type == DHCP_DISCOVER ? DHCP_OFFER : DHCP_ACK;
    if (type == DHCP_REQUEST && requestedAddress != 0 && requestedAddress != configuration.address)
        replyType = DHCP_NAK;

    u8 reply[ETHERNET_SIZE + IP_SIZE + UDP_SIZE + DHCP_SIZE + DHCP_OPTIONS_SIZE] = {};
    memcpy(&reply[0], BROADCAST_MAC, 6);
    memcpy(&reply[6], GATEWAY_MAC, 6);
    write16(&reply[12], TYPE_IP);

    u8* dhcp = &reply[ETHERNET_SIZE + IP_SIZE + UDP_SIZE];
    dhcp[0] = 2;
    dhcp[1] = 1;
    dhcp[2] = 6;
    memcpy(&dhcp[4], &request[4], 4);
    memcpy(&dhcp[28], &request[28], 16);
    write32(&dhcp[DHCP_SIZE], 0x63825363);
    u8* option = &dhcp[DHCP_SIZE + 4];
    auto addOption = [&option](u8 id, u32 value) {
        *option++ = id;
        *option++ = 4;
        write32(option, value);
        option += 4;
    };
    *option++ = 53;
    *option++ = 1;
    *option++ = replyType;
    addOption(54, gateway);
    if (replyType != DHCP_NAK)
    {
        write32(&dhcp[16], configuration.address);
        write32(&dhcp[20], gateway);
        addOption(1, configuration.netmask);
        addOption(3, gateway);
        addOption(6, configuration.dns);
        addOption(51, 24 * 60 * 60);
    }
    *option = 0xFF;

    u8* udp = &reply[ETHERNET_SIZE + IP_SIZE];
    int udpSize = sizeof(reply) - ETHERNET_SIZE - IP_SIZE;
    write16(&udp[0], 67);
    write16(&udp[2], 68);
    write16(&udp[4], udpSize);

    u8* replyIp = &reply[ETHERNET_SIZE];
    replyIp[0] = 0x45;
    write16(&replyIp[2], IP_SIZE + udpSize);
    replyIp[8] = 64;
    replyIp[9] = PROTOCOL_UDP;
    write32(&replyIp[12], gateway);
    write32(&replyIp[16], 0xFFFFFFFF);
    u32 sum = 0;
    for (int i = 0; i < IP_SIZE; i += 2)
        sum += read16(&replyIp[i]);
    write16(&replyIp[10], ~foldChecksum(sum));

    // Not mandatory, but some old homebrew requires it
    sum = PROTOCOL_UDP + udpSize;
    for (int i = 12; i < IP_SIZE; i += 2)
        sum += read16(&replyIp[i]);
    for (int i = 0; i < udpSize; i += 2)
        sum += read16(&udp[i]);
    u16 checksum = ~foldChecksum(sum);
    write16(&udp[6], checksum ? checksum : 0xFFFF);

    if (replyType == DHCP_ACK)
        consoleAddress = configuration.address;

    sendToConsole(reply, sizeof(reply));
    return true;
}

void LanDriver::handleInternetFrame(const u8* data, int len)
{
    // Net_Slirp only knows its own network, so its other packets make no sense for the console
    if (len > MAX_FRAME_SIZE || !hasCompleteIpHeader(data, len))
        return;

    u8 frame[MAX_FRAME_SIZE];
    memcpy(frame, data, len);
    memcpy(&frame[6], GATEWAY_MAC, 6);
    u8* ip = &frame[ETHERNET_SIZE];
    if (read32(&ip[16]) == SLIRP_CONSOLE && consoleAddress != 0)
        replaceAddress(ip, len - ETHERNET_SIZE, 16, consoleAddress);

    sendToConsole(frame, len);
}

}
