
## TP-Link Router Limitation
the majority TPLink consumer router's built-in OpenVPN server runs in **layer-3** routed mode (TUN) on a seperate 10.8.0.0/24 VPN subnet rather than placing the phone dicrectly in 192.168.1.0/24 .. As such, when establishing a connection with the router via OpenVPN, it leaves only 192.168.1.1 reachable.
The reason to that is: 
- subnet broadcatst at 192.168.1.255 are dropped at the router, as layer-2 subnet broadcast packets do not cross cross the **TUN** layer.
- The traffic is arriving from a foriegn subnet as it seems to other LAN devices. In other words, LAN devices will see the phone that is connected to this TP-Link router via OpenVPN as 10.8.0.x rather than 192.168.1.x

The workaround to this is to send the wake-on-lan's **magic packet** as a *unicast* directly to the server rather than broadcasting the packet to all network hosts.

A prerequisite to this is that we need to bind the server/edge device's IP and lock its MAC address in the router's ARP table so the router knows which Ethernet port to forward it to after shutdown. We should also keep the DHCP reservation.

Then, in the Wake-on-Lan app, when entering the target details, use the unicast address (which is server's IP address), as in the example below:

<img width="266" height="575" alt="image" src="https://github.com/user-attachments/assets/bd5d7f5c-6ac5-42e1-afe3-27153ab3dad6" />

