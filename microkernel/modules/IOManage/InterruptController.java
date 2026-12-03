package microkernel.modules.IOManage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

public final class InterruptController {

    private final Queue<Interrupt> pending = new ArrayDeque<>();
    private long nextSequence = 1;

    public synchronized Interrupt raise(String source, String type, String details) {
        if (source == null || source.isBlank() || type == null || type.isBlank()) {
            throw new IllegalArgumentException("El origen y el tipo de interrupción son obligatorios.");
        }
        Interrupt interrupt = new Interrupt(
            nextSequence++, source, type, details == null ? "" : details);
        pending.add(interrupt);
        return interrupt;
    }

    public synchronized Interrupt pollNext() {
        return pending.poll();
    }

    public synchronized List<Interrupt> getPendingInterrupts() {
        return List.copyOf(new ArrayList<>(pending));
    }

    public synchronized int getPendingCount() {
        return pending.size();
    }
}
