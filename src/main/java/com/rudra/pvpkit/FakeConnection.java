package com.rudra.pvpkit;

import java.net.InetSocketAddress;
import java.net.SocketAddress;

import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.listener.PacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.KeepAliveC2SPacket;
import net.minecraft.network.packet.s2c.common.KeepAliveS2CPacket;
import net.minecraft.server.network.ServerCommonNetworkHandler;
import net.minecraft.text.Text;

/**
 * A network connection that goes nowhere, for Dock the fake player.
 *
 * <p>A {@code ServerPlayerEntity} needs a {@code ClientConnection} so the
 * server can register him in the player list (tab list, entity tracking,
 * chunk sending). Dock has no real client, so every packet the server
 * tries to send him is silently dropped here, and the connection always
 * reports itself as open so the server never kicks him for disconnecting.
 * This is the same trick the Carpet mod uses for its fake players.</p>
 */
public final class FakeConnection extends ClientConnection {
	public FakeConnection() {
		super(NetworkSide.SERVERBOUND);
	}

	@Override
	public void send(Packet<?> packet) {
		// The server kicks a player whose keepalive goes unanswered
		// (~30s: ServerCommonNetworkHandler waits for the keepalive
		// reply, then disconnects with "disconnect.timeout"). Dock has
		// no client, so answer here: feed the keepalive straight back
		// into the network handler. Without this, /dock spawn works and
		// then Dock vanishes after ~30 seconds.
		if (packet instanceof KeepAliveS2CPacket keepAlive) {
			PacketListener listener = getPacketListener();
			if (listener instanceof ServerCommonNetworkHandler handler) {
				handler.onKeepAlive(new KeepAliveC2SPacket(keepAlive.getId()));
			}
		}
		// Every other packet is dropped — there is no client to send to.
	}

	@Override
	public void send(Packet<?> packet, PacketCallbacks callbacks) {
		// Drop the packet; do not run the callback.
	}

	@Override
	public void send(Packet<?> packet, PacketCallbacks callbacks, boolean flush) {
		// Drop the packet.
	}

	@Override
	public void tick() {
		// No channel to poll.
	}

	@Override
	public void flush() {
		// Nothing buffered.
	}

	@Override
	public boolean isOpen() {
		return true;
	}

	@Override
	public void disconnect(Text reason) {
		// Dock never disconnects on his own.
	}

	@Override
	public SocketAddress getAddress() {
		return new InetSocketAddress("127.0.0.1", 0);
	}
}
