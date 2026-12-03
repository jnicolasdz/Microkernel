package microkernel.modules.IOManage;

import java.util.List;

public final class SimulatedDisk {

    private final String name;
    private final DiskConfiguration configuration;
    private final DiskScheduler scheduler = new DiskScheduler();
    private int headCylinder;

    public SimulatedDisk(String name, DiskConfiguration configuration, int initialHeadCylinder) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("El nombre del disco no puede estar vacío.");
        }
        if (configuration == null) {
            throw new IllegalArgumentException("La configuración del disco es obligatoria.");
        }
        if (initialHeadCylinder < 0 || initialHeadCylinder >= configuration.getCylinders()) {
            throw new IllegalArgumentException("El cilindro inicial está fuera del disco.");
        }
        this.name = name;
        this.configuration = configuration;
        this.headCylinder = initialHeadCylinder;
    }

    public String getName() {
        return name;
    }

    public DiskConfiguration getConfiguration() {
        return configuration;
    }

    public int getHeadCylinder() {
        return headCylinder;
    }

    public List<Integer> scheduleRequests(
        List<Integer> requests, DiskSchedulingAlgorithm algorithm, HeadDirection direction
    ) {
        List<Integer> order = scheduler.schedule(
            headCylinder, requests, configuration.getCylinders(), algorithm, direction);
        if (!order.isEmpty()) {
            headCylinder = order.get(order.size() - 1);
        }
        return List.copyOf(order);
    }
}
