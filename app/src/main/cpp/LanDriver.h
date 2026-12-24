#ifndef LANDRIVER_H
#define LANDRIVER_H

#include <functional>
#include <memory>
#include "net/Net_Slirp.h"

namespace MelonDSAndroid
{

using namespace melonDS;

/** Addresses are in host byte order */
struct LanConfiguration
{
    /** The phone's address in its local network, or 0 if it's not in one */
    u32 address = 0;
    u32 netmask = 0;
    /** The name server for the console, or 0 to use the phone's */
    u32 dns = 0;
};

/**
 * Connects the console to the internet through the sockets of a normal app, which is what Net_Slirp does. In addition, the console gets the same address as the phone instead of one that
 * only exists inside the emulator. Online games tell each other their address, and other consoles in the same local network can only reach this one if it's a real one.
 *
 * Net_Slirp keeps using its own address for the console. The addresses are replaced in all packets that go in or out.
 */
class LanDriver : public NetDriver
{
public:
    /** @param getConfiguration called every time that the console connects to its access point */
    LanDriver(const Platform::SendPacketCallback& sendToConsole, std::function<LanConfiguration()> getConfiguration);

    int SendPacket(u8* data, int len) noexcept override;
    void RecvCheck() noexcept override;

private:
    void handleArp(const u8* frame, int len);
    bool handleDhcp(const u8* frame, int len);
    void handleInternetFrame(const u8* frame, int len);
    void learnConsole(const u8* mac, u32 address);

    Platform::SendPacketCallback sendToConsole;
    std::function<LanConfiguration()> getConfiguration;

    LanConfiguration configuration;
    u32 gateway = 0;
    u8 consoleMac[6] = {};
    u32 consoleAddress = 0;

    // Must be destroyed first, because it may still send something
    std::unique_ptr<Net_Slirp> internet;
};

}

#endif
