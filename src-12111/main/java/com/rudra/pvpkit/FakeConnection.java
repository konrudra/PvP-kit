package com.rudra.pvpkit;

import java.net.InetSocketAddress;
import java.net.SocketAddress;

import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.packet.Packet;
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
		// No client to send to — drop the packet.
	}

	@Override
	public void send(Packet<?> packet, ChannelFutureListener callbacks) {
		// Drop the packet; do not run the callback.
	}

	@Override
	public void send(Packet<?> packet, ChannelFutureListener callbacks, boolean flush) {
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
