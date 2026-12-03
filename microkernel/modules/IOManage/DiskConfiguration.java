package microkernel.modules.IOManage;

public final class DiskConfiguration {

    private final DiskType type;
    private final int sectorsPerTrack;
    private final int tracksPerCylinder;
    private final int cylinders;
    private final int rotationSpeedRpm;

    public DiskConfiguration(
        DiskType type,
        int sectorsPerTrack,
        int tracksPerCylinder,
        int cylinders,
        int rotationSpeedRpm
    ) {
        if (type == null) {
            throw new IllegalArgumentException("El tipo de disco no puede ser nulo.");
        }
        if (sectorsPerTrack < 1 || tracksPerCylinder < 1 || cylinders < 1) {
            throw new IllegalArgumentException(
                "Sectores, pistas por cilindro y cilindros deben ser positivos.");
        }
        if (rotationSpeedRpm < 0 || (type == DiskType.MAGNETIC && rotationSpeedRpm == 0)
            || (type == DiskType.SSD && rotationSpeedRpm != 0)) {
            throw new IllegalArgumentException(
                "Los discos magnéticos requieren RPM positivas y los SSD usan 0 RPM.");
        }
        try {
            Math.multiplyExact(
                Math.multiplyExact((long) sectorsPerTrack, tracksPerCylinder), cylinders);
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("La capacidad total del disco excede el rango válido.",
                exception);
        }
        this.type = type;
        this.sectorsPerTrack = sectorsPerTrack;
        this.tracksPerCylinder = tracksPerCylinder;
        this.cylinders = cylinders;
        this.rotationSpeedRpm = rotationSpeedRpm;
    }

    public DiskType getType() {
        return type;
    }

    public int getSectorsPerTrack() {
        return sectorsPerTrack;
    }

    public int getTracksPerCylinder() {
        return tracksPerCylinder;
    }

    public int getCylinders() {
        return cylinders;
    }

    public int getRotationSpeedRpm() {
        return rotationSpeedRpm;
    }

    public long getTotalSectors() {
        return (long) sectorsPerTrack * tracksPerCylinder * cylinders;
    }

    public double getAverageRotationalLatencyMillis() {
        return type == DiskType.SSD ? 0.0 : 30_000.0 / rotationSpeedRpm;
    }
}
