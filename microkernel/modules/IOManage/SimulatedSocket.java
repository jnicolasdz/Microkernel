package microkernel.modules.IOManage;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

public final class SimulatedSocket {

    private static final Object TRANSFER_LOCK = new Object();

    private final int processId;
    private final int bufferCapacity;
    private final Deque<byte[]> outgoing = new ArrayDeque<>();
    private final Deque<byte[]> incoming = new ArrayDeque<>();
    private SimulatedSocket peer;
    private int outgoingBytes;
    private int incomingBytes;
    private boolean closed;

    SimulatedSocket(int processId, int bufferCapacity) {
        this.processId = processId;
        this.bufferCapacity = bufferCapacity;
    }

    void connect(SimulatedSocket peer) {
        this.peer = peer;
    }

    public int getProcessId() {
        return processId;
    }

    public synchronized int getPendingOutputBytes() {
        ensureOpen();
        return outgoingBytes;
    }

    public synchronized int getPendingInputBytes() {
        ensureOpen();
        return incomingBytes;
    }

    public synchronized int send(byte[] packet) {
        ensureOpen();
        if (peer == null) {
            throw new IllegalStateException("El socket no está conectado.");
        }
        if (packet == null || packet.length == 0) {
            throw new IllegalArgumentException("El paquete no puede estar vacío.");
        }
        if (packet.length > bufferCapacity - outgoingBytes) {
            throw new IllegalStateException("El buffer de salida no tiene espacio suficiente.");
        }
        outgoing.add(Arrays.copyOf(packet, packet.length));
        outgoingBytes += packet.length;
        return packet.length;
    }

    public int flush() {
        synchronized (TRANSFER_LOCK) {
            SimulatedSocket destination;
            synchronized (this) {
                ensureOpen();
                destination = peer;
                if (destination == null) {
                    throw new IllegalStateException("El socket no está conectado.");
                }
            }
            int transferredBytes = 0;
            while (true) {
                byte[] packet;
                synchronized (this) {
                    ensureOpen();
                    packet = outgoing.peek();
                    if (packet == null) {
                        return transferredBytes;
                    }
                }
                destination.accept(packet);
                synchronized (this) {
                    outgoing.remove();
                    outgoingBytes -= packet.length;
                }
                transferredBytes += packet.length;
            }
        }
    }

    public synchronized byte[] receive(int maximumBytes) {
        ensureOpen();
        if (maximumBytes < 1) {
            throw new IllegalArgumentException("La cantidad máxima debe ser positiva.");
        }
        byte[] packet = incoming.peek();
        if (packet == null) {
            return new byte[0];
        }
        if (packet.length > maximumBytes) {
            throw new IllegalArgumentException("El buffer receptor es menor que el paquete disponible.");
        }
        incoming.remove();
        incomingBytes -= packet.length;
        return Arrays.copyOf(packet, packet.length);
    }

    synchronized void close() {
        closed = true;
        outgoing.clear();
        incoming.clear();
        outgoingBytes = 0;
        incomingBytes = 0;
    }

    private synchronized void accept(byte[] packet) {
        ensureOpen();
        if (packet.length > bufferCapacity - incomingBytes) {
            throw new IllegalStateException("El buffer de entrada remoto está lleno.");
        }
        incoming.add(Arrays.copyOf(packet, packet.length));
        incomingBytes += packet.length;
    }

    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("El socket está cerrado.");
        }
    }
}
