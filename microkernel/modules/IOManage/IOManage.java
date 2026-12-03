package microkernel.modules.IOManage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import microkernel.core.MicroKernel;
import microkernel.core.Module;
import microkernel.modules.memory_manage.MemoryManage;
import microkernel.modules.process_manage.Process;

public class IOManage extends Module<IOManage> {

    private final Map<String, SimulatedDisk> disks = new HashMap<>();
    private final Map<String, DeviceController> devices = new HashMap<>();
    private final List<SimulatedSocket> sockets = new ArrayList<>();
    private final InterruptController interruptController = new InterruptController();
    private final DMAChannel dmaChannel = new DMAChannel();
    private final SimulatedNetwork network = new SimulatedNetwork();
    private boolean active = true;

    public IOManage(MicroKernel kernel) {
        super(kernel);
        if (kernel == null) {
            throw new IllegalArgumentException("El microkernel no puede ser nulo.");
        }
    }

    public SimulatedDisk createDisk(
        String name, DiskConfiguration configuration, int initialHeadCylinder
    ) {
        ensureActive();
        if (disks.containsKey(name)) {
            throw new IllegalStateException("Ya existe un disco llamado " + name + ".");
        }
        SimulatedDisk disk = new SimulatedDisk(name, configuration, initialHeadCylinder);
        disks.put(name, disk);
        return disk;
    }

    public SimulatedDisk getDisk(String name) {
        ensureActive();
        SimulatedDisk disk = disks.get(name);
        if (disk == null) {
            throw new NoSuchElementException("No existe el disco: " + name);
        }
        return disk;
    }

    public Map<String, SimulatedDisk> getDisks() {
        ensureActive();
        return Map.copyOf(disks);
    }

    public DeviceController registerDevice(String deviceId) {
        ensureActive();
        if (devices.containsKey(deviceId)) {
            throw new IllegalStateException("Ya existe un dispositivo llamado " + deviceId + ".");
        }
        DeviceController device = new DeviceController(deviceId, interruptController);
        devices.put(deviceId, device);
        return device;
    }

    public DeviceController getDevice(String deviceId) {
        ensureActive();
        DeviceController device = devices.get(deviceId);
        if (device == null) {
            throw new NoSuchElementException("No existe el dispositivo: " + deviceId);
        }
        return device;
    }

    public InterruptController getInterruptController() {
        ensureActive();
        return interruptController;
    }

    public DMAChannel getDmaChannel() {
        ensureActive();
        return dmaChannel;
    }

    public int transferToMemory(
        String deviceId, Process process, int processMemoryOffset, int length
    ) {
        ensureActive();
        MemoryManage memory = kernel.invoke_module(MemoryManage.class);
        if (memory == null) {
            throw new IllegalStateException("Debe cargarse MemoryManage antes de iniciar DMA.");
        }
        return dmaChannel.transferToMemory(
            getDevice(deviceId), memory, process, processMemoryOffset, length);
    }

    public List<SimulatedSocket> createSocketPair(
        int firstProcessId, int secondProcessId, int bufferCapacity
    ) {
        ensureActive();
        List<SimulatedSocket> pair = network.createSocketPair(
            firstProcessId, secondProcessId, bufferCapacity);
        sockets.addAll(pair);
        return pair;
    }

    public int sendPacket(SimulatedSocket socket, byte[] packet) {
        ensureOwnedSocket(socket);
        int sent = socket.send(packet);
        socket.flush();
        return sent;
    }

    public byte[] receivePacket(SimulatedSocket socket, int maximumBytes) {
        ensureOwnedSocket(socket);
        return socket.receive(maximumBytes);
    }

    private void ensureOwnedSocket(SimulatedSocket socket) {
        ensureActive();
        if (socket == null || !sockets.contains(socket)) {
            throw new IllegalArgumentException("El socket no pertenece a este módulo de E/S.");
        }
    }

    private void ensureActive() {
        if (!active) {
            throw new IllegalStateException("El módulo de E/S ya fue detenido.");
        }
    }

    @Override
    protected String verbose() {
        return "IOManage: " + disks.size() + " discos, " + devices.size()
            + " dispositivos y " + sockets.size() + " sockets.";
    }

    @Override
    protected void init() {
        ensureActive();
    }

    @Override
    protected void exit() {
        network.stop(sockets);
        for (DeviceController device : devices.values()) {
            device.stop();
        }
        disks.clear();
        devices.clear();
        sockets.clear();
        active = false;
    }
}
