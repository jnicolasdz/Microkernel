package microkernel.modules.IOManage;

import java.io.ByteArrayOutputStream;

public final class DeviceController {

    private final String deviceId;
    private final InterruptController interruptController;
    private final ByteArrayOutputStream dmaOutput = new ByteArrayOutputStream();
    private boolean active = true;

    public DeviceController(String deviceId, InterruptController interruptController) {
        if (deviceId == null || deviceId.isBlank()) {
            throw new IllegalArgumentException("El identificador del dispositivo es obligatorio.");
        }
        if (interruptController == null) {
            throw new IllegalArgumentException("El controlador de interrupciones es obligatorio.");
        }
        this.deviceId = deviceId;
        this.interruptController = interruptController;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public synchronized void queueDmaData(byte[] data) {
        ensureActive();
        if (data == null) {
            throw new IllegalArgumentException("Los datos DMA no pueden ser nulos.");
        }
        dmaOutput.write(data, 0, data.length);
    }

    synchronized byte[] peekDmaData(int length) {
        ensureActive();
        if (length < 1 || length > dmaOutput.size()) {
            throw new IllegalStateException("El controlador no tiene suficientes datos para DMA.");
        }
        return dmaOutput.toByteArray().length == length
            ? dmaOutput.toByteArray()
            : java.util.Arrays.copyOf(dmaOutput.toByteArray(), length);
    }

    synchronized void consumeDmaData(int length) {
        ensureActive();
        byte[] remaining = dmaOutput.toByteArray();
        if (length < 1 || length > remaining.length) {
            throw new IllegalStateException("La cantidad de datos DMA no está disponible.");
        }
        dmaOutput.reset();
        dmaOutput.write(remaining, length, remaining.length - length);
    }

    public synchronized int getPendingDmaBytes() {
        ensureActive();
        return dmaOutput.size();
    }

    public Interrupt generateInterrupt(String type, String details) {
        ensureActive();
        return interruptController.raise(deviceId, type, details);
    }

    synchronized void stop() {
        dmaOutput.reset();
        active = false;
    }

    private void ensureActive() {
        if (!active) {
            throw new IllegalStateException("El controlador del dispositivo está detenido.");
        }
    }
}
