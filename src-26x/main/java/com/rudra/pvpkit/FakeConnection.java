package com.rudra.pvpkit;

import java.net.InetSocketAddress;
import java.net.SocketAddress;

import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

/**
 * A network connection that goes nowhere, for Dock the fake player.
 *
 * <p>A {@code ServerPlayer} needs a {@code Connection} so the server can
 * register him in the player list (tab list, entity tracking, chunk
 * sending). Dock has no real client, so every packet the server tries to
 * send him is silently dropped here, and the connection always reports
 * itself as connected so the server never kicks him for disconnecting.
 * This is the same trick the Carpet mod uses for its fake players.</p>
 */
public final class FakeConnection extends Connection {
	public FakeConnection() {
		super(PacketFlow.SERVERBOUND);
	}

	@Override
	public void send(Packet<?> packet) {
		// No client to send to — drop the packet.
	}

	@Override
	public void send(Packet<?> packet, ChannelFutureListener listener) {
		// Drop the packet; do not run the listener.
	}

	@Override
	public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {
		// Drop the packet.
	}

	@Override
	public void tick() {
		// No channel to poll.
	}

	@Override
	public void flushChannel() {
		// Nothing buffered.
	}

	@Override
	public boolean isConnected() {
		return true;
	}

	@Override
	public void disconnect(Component reason) {
		// Dock never disconnects on his own.
	}

	@Override
	public SocketAddress getRemoteAddress() {
		return new InetSocketAddress("127.0.0.1", 0);
	}
}
