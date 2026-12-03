package microkernel.modules.IOManage;

import microkernel.modules.memory_manage.MemoryManage;
import microkernel.modules.process_manage.Process;

public final class DMAChannel {

    private boolean busy;
    private long completedTransfers;

    public synchronized int transferToMemory(
        DeviceController device, MemoryManage memory, Process process,
        int processMemoryOffset, int length
    ) {
        if (device == null || memory == null || process == null) {
            throw new IllegalArgumentException(
                "El dispositivo, la memoria y el proceso son obligatorios.");
        }
        if (length < 1) {
            throw new IllegalArgumentException("La longitud de la transferencia debe ser positiva.");
        }
        if (busy) {
            throw new IllegalStateException("El canal DMA ya está ocupado.");
        }

        busy = true;
        try {
            if (!memory.validateAccess(process, processMemoryOffset, length)) {
                throw new IllegalArgumentException(
                    "El rango DMA no pertenece a la memoria asignada al proceso.");
            }
            byte[] data = device.peekDmaData(length);
            memory.writeProcessMemory(process, processMemoryOffset, data);
            device.consumeDmaData(length);
            completedTransfers++;
            device.generateInterrupt("DMA_COMPLETED", length + " bytes transferidos a RAM.");
            return length;
        } finally {
            busy = false;
        }
    }

    public synchronized boolean isBusy() {
        return busy;
    }

    public synchronized long getCompletedTransfers() {
        return completedTransfers;
    }
}
