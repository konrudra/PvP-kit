package com.rudra.pvpkit;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.Objects;

import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;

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

	/** The play-phase listener registered by {@link #setupInboundProtocol}. */
	private PacketListener listener;

	/**
	 * Register the play-phase packet listener WITHOUT touching the Netty
	 * channel.
	 *
	 * <p>Vanilla's {@code Connection.setupInboundProtocol} ends with
	 * {@code this.channel.writeAndFlush(...)} — but a fake connection has
	 * no Netty channel: {@code channel} is null until a real client
	 * connects (it is only set in {@code channelActive}). Calling the
	 * vanilla method therefore throws a NullPointerException inside
	 * {@code PlayerList.placeNewPlayer}, the join aborts before Dock is
	 * added to the player list, and {@code /dock spawn} fails with Dock
	 * never appearing. That was the v2.0.0 spawn bug on every version.
	 * This override does exactly the same flow/protocol validation and
	 * listener bookkeeping as vanilla, minus the channel write, and keeps
	 * the listener in {@link #listener} so {@link #getPacketListener()}
	 * (used by the keepalive answer below) still finds it. Herobot solves
	 * the same problem by giving its fake connection a real
	 * EmbeddedChannel; we keep the connection channel-less and skip the
	 * write instead — same result, no mixin needed.</p>
	 */
	@Override
	public <T extends PacketListener> void setupInboundProtocol(ProtocolInfo<T> protocol, T packetListener) {
		Objects.requireNonNull(packetListener, "packetListener");
		if (packetListener.flow() != this.getReceiving()) {
			throw new IllegalStateException("Trying to set listener for wrong side: connection is "
					+ this.getReceiving() + ", but listener is " + packetListener.flow());
		}
		if (protocol.id() != packetListener.protocol()) {
			throw new IllegalStateException("Listener protocol (" + packetListener.protocol()
					+ ") does not match requested one " + protocol.id());
		}
		this.listener = packetListener;
	}

	@Override
	public PacketListener getPacketListener() {
		return this.listener;
	}

	@Override
	public void send(Packet<?> packet) {
		// The server kicks a player whose keepalive goes unanswered
		// (~15s: ServerCommonPacketListenerImpl waits for the keepalive
		// reply, then disconnects with "disconnect.timeout"). Dock has
		// no client, so answer here: feed the keepalive straight back
		// into the network handler. Without this, /dock spawn works and
		// then Dock vanishes after ~15 seconds.
		if (packet instanceof ClientboundKeepAlivePacket keepAlive) {
			PacketListener listener = getPacketListener();
			if (listener instanceof ServerCommonPacketListenerImpl handler) {
				handler.handleKeepAlive(new ServerboundKeepAlivePacket(keepAlive.getId()));
			}
		}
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
