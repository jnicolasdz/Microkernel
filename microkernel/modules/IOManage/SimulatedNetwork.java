package microkernel.modules.IOManage;

import java.util.List;

public final class SimulatedNetwork {

    private boolean active = true;

    public List<SimulatedSocket> createSocketPair(
        int firstProcessId, int secondProcessId, int bufferCapacity
    ) {
        ensureActive();
        if (firstProcessId < 1 || secondProcessId < 1 || firstProcessId == secondProcessId) {
            throw new IllegalArgumentException("Se requieren dos procesos distintos y válidos.");
        }
        if (bufferCapacity < 1) {
            throw new IllegalArgumentException("La capacidad de los buffers debe ser positiva.");
        }
        SimulatedSocket first = new SimulatedSocket(firstProcessId, bufferCapacity);
        SimulatedSocket second = new SimulatedSocket(secondProcessId, bufferCapacity);
        first.connect(second);
        second.connect(first);
        return List.of(first, second);
    }

    void stop(List<SimulatedSocket> sockets) {
        active = false;
        for (SimulatedSocket socket : sockets) {
            socket.close();
        }
    }

    private void ensureActive() {
        if (!active) {
            throw new IllegalStateException("La red simulada ya fue detenida.");
        }
    }
}
