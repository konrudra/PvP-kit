package com.rudra.pvpkit;

import java.net.InetSocketAddress;
import java.net.SocketAddress;

import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.state.NetworkState;
import net.minecraft.network.listener.PacketListener;
import net.minecraft.network.packet.c2s.common.KeepAliveC2SPacket;
import net.minecraft.network.packet.s2c.common.KeepAliveS2CPacket;
import net.minecraft.server.network.ServerCommonNetworkHandler;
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

	/** The play-phase listener registered by {@link #transitionInbound}. */
	private PacketListener listener;

	/**
	 * Register the play-phase packet listener WITHOUT touching the Netty
	 * channel.
	 *
	 * <p>Vanilla's {@code ClientConnection.transitionInbound} ends with
	 * {@code this.channel.writeAndFlush(...)} — but a fake connection has
	 * no Netty channel: {@code channel} is null until a real client
	 * connects (it is only set in {@code channelActive}). Calling the
	 * vanilla method therefore throws a NullPointerException inside
	 * {@code PlayerManager.onPlayerConnect}, the join aborts before Dock
	 * is added to the player list, and {@code /dock spawn} fails with
	 * Dock never appearing. That was the v2.0.0 spawn bug on every
	 * version. This override does exactly the same side/phase validation
	 * and listener bookkeeping as vanilla, minus the channel write, and
	 * keeps the listener in {@link #listener} so {@link #getPacketListener()}
	 * (used by the keepalive answer below) still finds it. Herobot solves
	 * the same problem by giving its fake connection a real
	 * EmbeddedChannel; we keep the connection channel-less and skip the
	 * write instead — same result, no mixin needed.</p>
	 */
	@Override
	public <T extends PacketListener> void transitionInbound(NetworkState<T> state, T packetListener) {
		if (packetListener.getSide() != this.getSide()) {
			throw new IllegalStateException("Trying to set listener for wrong side: connection is "
					+ this.getSide() + ", but listener is " + packetListener.getSide());
		}
		if (state.id() != packetListener.getPhase()) {
			throw new IllegalStateException("Listener protocol (" + packetListener.getPhase()
					+ ") does not match requested one " + state.id());
		}
		if (state.side() != this.getSide()) {
			throw new IllegalStateException("Invalid inbound protocol: " + state.id());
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
