package microkernel.modules.memory_manage;

/** Representa una región contigua del mapa de memoria. */
public class MemoryBlock {
    private final int start;
    private final int size;
    private final Integer ownerPid;

    public MemoryBlock(int start, int size, Integer ownerPid) {
        this.start = start;
        this.size = size;
        this.ownerPid = ownerPid;
    }

    public int getStart() { return start; }
    public int getSize() { return size; }
    public Integer getOwnerPid() { return ownerPid; }
    public boolean isFree() { return ownerPid == null; }
}
