package microkernel.modules.process_manage;

/** Representa un proceso administrado por el módulo de procesos. */
public class Process {
    private final int id;
    private final String name;
    private String state;
    private final int priority;
    private final int burst;
    private int remainingBurst;
    private int cpuUsed;
    private final int memoryNeed;
    private Integer memoryStart;
    private int memorySize;
    private int pc;
    private int sp;
    private int acc;
    private final int createdAt;
    private boolean memoryAllocated;

    public Process(int id, String name, String state, int priority, int burst,
                   int memoryNeed, int createdAt) {
        this.id = id;
        this.name = name;
        this.state = state;
        this.priority = priority;
        this.burst = burst;
        this.remainingBurst = burst;
        this.cpuUsed = 0;
        this.memoryNeed = memoryNeed;
        this.memoryStart = null;
        this.memorySize = 0;
        this.pc = 0;
        this.sp = 0;
        this.acc = 0;
        this.createdAt = createdAt;
        this.memoryAllocated = false;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public int getPriority() { return priority; }
    public int getBurst() { return burst; }
    public int getRemainingBurst() { return remainingBurst; }
    public int getCpuUsed() { return cpuUsed; }
    public int getMemoryNeed() { return memoryNeed; }
    public Integer getMemoryStart() { return memoryStart; }
    public void setMemoryStart(Integer memoryStart) { this.memoryStart = memoryStart; }
    public int getMemorySize() { return memorySize; }
    public void setMemorySize(int memorySize) { this.memorySize = memorySize; }
    public int getPc() { return pc; }
    public void incrementPc() { pc++; }
    public int getSp() { return sp; }
    public int getAcc() { return acc; }
    public void incrementAcc() { acc++; }
    public int getCreatedAt() { return createdAt; }
    public boolean isMemoryAllocated() { return memoryAllocated; }
    public void setMemoryAllocated(boolean memoryAllocated) {
        this.memoryAllocated = memoryAllocated;
    }

    public void executeOneTick() {
        cpuUsed++;
        remainingBurst--;
        pc++;
        acc++;
    }
}
