package microkernel.modules.memory_manage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import microkernel.core.MicroKernel;
import microkernel.core.Module;
import microkernel.modules.process_manage.Process;

/** Servidor de memoria simulada del microkernel. */
public class MemoryManage extends Module<MemoryManage> {

    public static final String FIXED = "fixed";
    public static final String DYNAMIC = "dynamic";
    public static final String FIRST_FIT = "first-fit";
    public static final String BEST_FIT = "best-fit";
    public static final String WORST_FIT = "worst-fit";

    private final int totalMemory;
    private String scheme;
    private String strategy;
    private final List<MemoryRegion> regions;
    private final Map<Integer, Process> allocatedProcesses;

    public MemoryManage(MicroKernel kernel, int totalMemory) {
        this(kernel, totalMemory, DYNAMIC, FIRST_FIT);
    }

    public MemoryManage(MicroKernel kernel, int totalMemory, String scheme, String strategy) {
        super(kernel);
        if (kernel == null) {
            throw new IllegalArgumentException("El microkernel no puede ser nulo.");
        }
        if (totalMemory < 1) {
            throw new IllegalArgumentException("La memoria total debe ser positiva.");
        }
        this.totalMemory = totalMemory;
        this.regions = new ArrayList<>();
        this.allocatedProcesses = new LinkedHashMap<>();
        configure(scheme, strategy);
    }

    public void configure(String scheme, String strategy) {
        if (scheme == null || !(FIXED.equals(scheme) || DYNAMIC.equals(scheme))) {
            throw new IllegalArgumentException("Esquema no soportado: " + scheme);
        }
        if (strategy == null || !(FIRST_FIT.equals(strategy)
                || BEST_FIT.equals(strategy) || WORST_FIT.equals(strategy))) {
            throw new IllegalArgumentException("Estrategia no soportada: " + strategy);
        }
        if (!allocatedProcesses.isEmpty()) {
            throw new IllegalStateException("No se puede reconfigurar memoria con asignaciones activas.");
        }
        this.scheme = scheme;
        this.strategy = strategy;
        regions.clear();
        regions.add(new MemoryRegion(0, totalMemory, null));
    }

    public void configureFixedPartitions(int... partitionSizes) {
        ensureActive();
        if (!FIXED.equals(scheme)) {
            throw new IllegalStateException("El esquema fijo debe estar activo.");
        }
        if (!allocatedProcesses.isEmpty()) {
            throw new IllegalStateException("No se puede reconfigurar memoria con asignaciones activas.");
        }
        if (partitionSizes == null || partitionSizes.length == 0) {
            throw new IllegalArgumentException("Debe configurar al menos una partición.");
        }
        int sum = 0;
        regions.clear();
        for (int size : partitionSizes) {
            if (size < 1) {
                throw new IllegalArgumentException("Las particiones deben tener tamaño positivo.");
            }
            if (sum > totalMemory - size) {
                throw new IllegalArgumentException("Las particiones exceden la memoria total.");
            }
            regions.add(new MemoryRegion(sum, size, null));
            sum += size;
        }
    }

    public boolean allocate(Process process) {
        ensureActive();
        if (process == null) {
            throw new IllegalArgumentException("El proceso no puede ser nulo.");
        }
        if (process.isMemoryAllocated()) {
            throw new IllegalStateException("El proceso ya tiene memoria asignada.");
        }
        int requested = process.getMemoryNeed();
        if (requested < 0) {
            throw new IllegalArgumentException("La memoria requerida no puede ser negativa.");
        }

        MemoryRegion selected = selectRegion(requested);
        if (selected == null) {
            return false;
        }

        int waste = selected.size - requested;
        if (FIXED.equals(scheme)) {
            selected.ownerPid = process.getId();
        } else {
            if (waste == 0) {
                selected.ownerPid = process.getId();
            } else {
                int selectedIndex = regions.indexOf(selected);
                selected.ownerPid = process.getId();
                regions.add(selectedIndex + 1,
                    new MemoryRegion(selected.start + requested, waste, null));
                selected.size = requested;
            }
        }

        process.setMemoryStart(selected.start);
        process.setMemorySize(requested);
        process.setMemoryAllocated(true);
        allocatedProcesses.put(process.getId(), process);
        return true;
    }

    public boolean free(Process process) {
        ensureActive();
        if (process == null) {
            throw new IllegalArgumentException("El proceso no puede ser nulo.");
        }
        if (!process.isMemoryAllocated()) {
            return false;
        }
        MemoryRegion region = findByOwner(process.getId());
        if (region == null) {
            return false;
        }
        region.ownerPid = null;
        allocatedProcesses.remove(process.getId());
        process.setMemoryAllocated(false);
        process.setMemoryStart(null);
        process.setMemorySize(0);
        if (DYNAMIC.equals(scheme)) {
            mergeAdjacentFreeRegions();
        }
        return true;
    }

    public boolean free(int pid) {
        Process process = allocatedProcesses.get(pid);
        return process != null && free(process);
    }

    public boolean validateAccess(Process process, int offset, int length) {
        ensureActive();
        if (process == null) {
            throw new IllegalArgumentException("El proceso no puede ser nulo.");
        }
        if (offset < 0 || length < 0) {
            return false;
        }
        if (!process.isMemoryAllocated() || process.getMemoryStart() == null) {
            return false;
        }
        return offset <= process.getMemorySize()
            && length <= process.getMemorySize() - offset;
    }

    public void compact() {
        ensureActive();
        if (!DYNAMIC.equals(scheme)) {
            throw new IllegalStateException("La compactación solo aplica a memoria dinámica.");
        }
        mergeAdjacentFreeRegions();

        List<MemoryRegion> allocated = new ArrayList<>();
        List<MemoryRegion> free = new ArrayList<>();
        for (MemoryRegion region : regions) {
            if (region.ownerPid == null) {
                free.add(region);
            } else {
                allocated.add(region);
            }
        }
        allocated.sort(Comparator.comparingInt(region -> region.start));

        regions.clear();
        int cursor = 0;
        for (MemoryRegion region : allocated) {
            region.start = cursor;
            Process process = allocatedProcesses.get(region.ownerPid);
            if (process != null) {
                process.setMemoryStart(cursor);
            }
            regions.add(region);
            cursor += region.size;
        }
        if (cursor < totalMemory) {
            regions.add(new MemoryRegion(cursor, totalMemory - cursor, null));
        }
    }

    public int getFreeMemory() {
        ensureActive();
        int free = 0;
        for (MemoryRegion region : regions) {
            if (region.ownerPid == null) {
                free += region.size;
            }
        }
        if (FIXED.equals(scheme)) {
            int configured = 0;
            for (MemoryRegion region : regions) {
                configured += region.size;
            }
            return configured == 0 ? 0 : free;
        }
        return free;
    }

    public int getAllocatedMemory() {
        ensureActive();
        int allocated = 0;
        for (MemoryRegion region : regions) {
            if (region.ownerPid != null) {
                allocated += region.size;
            }
        }
        return FIXED.equals(scheme) ? allocated : totalMemory - getFreeMemory();
    }

    public int getInternalFragmentation() {
        ensureActive();
        if (!FIXED.equals(scheme)) {
            return 0;
        }
        int waste = 0;
        for (MemoryRegion region : regions) {
            if (region.ownerPid != null) {
                Process process = allocatedProcesses.get(region.ownerPid);
                if (process != null) {
                    waste += region.size - process.getMemoryNeed();
                }
            }
        }
        return waste;
    }

    public int getExternalFragmentation() {
        ensureActive();
        if (!DYNAMIC.equals(scheme)) {
            return 0;
        }
        int total = 0;
        boolean inFreeHole = false;
        for (MemoryRegion region : regions) {
            if (region.ownerPid == null) {
                total += region.size;
            }
        }
        return total;
    }

    public int getLargestFreeBlock() {
        ensureActive();
        int largest = 0;
        for (MemoryRegion region : regions) {
            if (region.ownerPid == null && region.size > largest) {
                largest = region.size;
            }
        }
        return largest;
    }

    public List<MemoryBlock> getMemoryMap() {
        ensureActive();
        List<MemoryBlock> map = new ArrayList<>();
        for (MemoryRegion region : regions) {
            map.add(new MemoryBlock(region.start, region.size, region.ownerPid));
        }
        return Collections.unmodifiableList(map);
    }

    public int getTotalMemory() { ensureActive(); return totalMemory; }
    public String getScheme() { ensureActive(); return scheme; }
    public String getStrategy() { ensureActive(); return strategy; }

    private MemoryRegion selectRegion(int requested) {
        if (requested == 0) {
            for (MemoryRegion region : regions) {
                if (region.ownerPid == null && region.size >= requested) {
                    return region;
                }
            }
            return null;
        }

        MemoryRegion selected = null;
        for (MemoryRegion region : regions) {
            if (region.ownerPid != null || region.size < requested) {
                continue;
            }
            if (FIXED.equals(scheme)) {
                if (selected == null || region.size < selected.size) {
                    selected = region;
                }
            } else if (FIRST_FIT.equals(strategy)) {
                return region;
            } else if (selected == null
                    || (BEST_FIT.equals(strategy) && region.size < selected.size)
                    || (WORST_FIT.equals(strategy) && region.size > selected.size)) {
                selected = region;
            }
        }
        return selected;
    }

    private MemoryRegion findByOwner(int pid) {
        for (MemoryRegion region : regions) {
            if (region.ownerPid != null && region.ownerPid == pid) {
                return region;
            }
        }
        return null;
    }

    private void mergeAdjacentFreeRegions() {
        for (int i = 0; i < regions.size() - 1;) {
            MemoryRegion current = regions.get(i);
            MemoryRegion next = regions.get(i + 1);
            if (current.ownerPid == null && next.ownerPid == null) {
                current.size += next.size;
                regions.remove(i + 1);
            } else {
                i++;
            }
        }
    }

    private void ensureActive() {
        if (scheme == null) {
            throw new IllegalStateException("El módulo de memoria ya fue detenido.");
        }
    }

    @Override
    protected String verbose() {
        return "MemoryManage: " + scheme + "/" + strategy + ", "
            + getFreeMemory() + " KB libres de " + totalMemory + " KB.";
    }

    @Override
    protected void init() {
        ensureActive();
    }

    @Override
    protected void exit() {
        regions.clear();
        allocatedProcesses.clear();
        scheme = null;
        strategy = null;
    }

    private static class MemoryRegion {
        private int start;
        private int size;
        private Integer ownerPid;

        private MemoryRegion(int start, int size, Integer ownerPid) {
            this.start = start;
            this.size = size;
            this.ownerPid = ownerPid;
        }
    }
}
