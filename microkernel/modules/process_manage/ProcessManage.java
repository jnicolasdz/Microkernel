package microkernel.modules.process_manage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import microkernel.core.MicroKernel;
import microkernel.core.Module;
import microkernel.modules.memory_manage.MemoryManage;

/**
 * Módulo de gestión y planificación de procesos del microkernel.
   Round Robin, prioridad y SJF.
 */
public class ProcessManage extends Module<ProcessManage> {

    private String strategy;
    private int quantum;
    private int nextPid = 1;
    private final Map<Integer, Process> processes = new LinkedHashMap<>();
    private final List<Integer> readyQueue = new ArrayList<>();
    private final List<Integer> blocked = new ArrayList<>();
    private Integer runningPid;
    private int tickCount;
    private int quantumUsed;

    public ProcessManage(MicroKernel kernel) {
        this(kernel, "round-robin", 3);
    }

    public ProcessManage(MicroKernel kernel, String strategy, int quantum) {
        super(kernel);
        if (kernel == null) {
            throw new IllegalArgumentException("El microkernel no puede ser nulo.");
        }
        setStrategy(strategy, quantum);
    }

    public void setStrategy(String strategy, int quantum) {
        if (strategy == null || strategy.isBlank()) {
            throw new IllegalArgumentException("La estrategia no puede estar vacía.");
        }
        if (!(strategy.equals("round-robin") || strategy.equals("priority") || strategy.equals("sjf"))) {
            throw new IllegalArgumentException("Estrategia no soportada: " + strategy);
        }
        if (quantum < 1) {
            throw new IllegalArgumentException("El quantum debe ser positivo.");
        }
        this.strategy = strategy;
        this.quantum = quantum;
        this.quantumUsed = 0;
    }

    public Process createProcess(String name, int priority, int burst, int memoryNeed) {
        ensureActive();
        if (priority < 0) {
            throw new IllegalArgumentException("La prioridad no puede ser negativa.");
        }
        if (burst < 1) {
            throw new IllegalArgumentException("La ráfaga debe ser positiva.");
        }
        if (memoryNeed < 0) {
            throw new IllegalArgumentException("La memoria requerida no puede ser negativa.");
        }

        int pid = nextPid++;
        String processName = (name == null || name.isBlank()) ? "P" + pid : name;
        Process process = new Process(pid, processName, "new", priority, burst,
            memoryNeed, tickCount);
        MemoryManage memory = kernel.invoke_module(MemoryManage.class);
        if (memory != null && !memory.allocate(process)) {
            nextPid--;
            throw new IllegalStateException("ENOMEM: Memoria insuficiente para el proceso " + processName + ".");
        }

        processes.put(pid, process);
        readyQueue.add(pid);
        process.setState("ready");
        return process;
    }

    private Integer selectNextPid() {
        if (readyQueue.isEmpty()) {
            return null;
        }

        Integer selectedPid;
        if ("priority".equals(strategy)) {
            selectedPid = readyQueue.stream()
                .min(Comparator.comparingInt((Integer pid) -> processes.get(pid).getPriority())
                    .reversed()
                    .thenComparingInt(pid -> pid))
                .orElse(null);
        } else if ("sjf".equals(strategy)) {
            selectedPid = readyQueue.stream()
                .min(Comparator.comparingInt((Integer pid) -> processes.get(pid).getRemainingBurst())
                    .thenComparingInt(pid -> pid))
                .orElse(null);
        } else {
            selectedPid = readyQueue.get(0);
        }

        if (selectedPid != null) {
            readyQueue.remove(selectedPid);
        }
        return selectedPid;
    }

    public Process scheduleNext() {
        ensureActive();
        Integer selectedPid = selectNextPid();
        if (selectedPid == null) {
            return null;
        }

        Process process = processes.get(selectedPid);
        runningPid = selectedPid;
        quantumUsed = 0;
        process.setState("running");
        process.incrementPc();
        return process;
    }

    public ScheduleResult tick() {
        ensureActive();
        tickCount++;

        if (runningPid == null) {
            Process selected = scheduleNext();
            if (selected == null) {
                return null;
            }
            return new ScheduleResult(selected, "running", true);
        }

        Process running = processes.get(runningPid);
        if (running == null) {
            runningPid = null;
            return null;
        }

        running.executeOneTick();
        quantumUsed++;

        if (running.getRemainingBurst() <= 0) {
            running.setState("terminated");
            MemoryManage memory = kernel.invoke_module(MemoryManage.class);
            if (memory != null) {
                memory.free(running);
            }
            runningPid = null;
            quantumUsed = 0;
            return new ScheduleResult(running, "terminated");
        }

        if ("round-robin".equals(strategy) && quantumUsed >= quantum) {
            running.setState("ready");
            readyQueue.add(runningPid);
            runningPid = null;
            quantumUsed = 0;
            return new ScheduleResult(running, "context-switch");
        }

        return new ScheduleResult(running, "running");
    }

    public boolean blockProcess(int pid) {
        ensureActive();
        Process process = processes.get(pid);
        if (process == null) {
            return false;
        }
        if (runningPid != null && runningPid == pid) {
            runningPid = null;
            quantumUsed = 0;
        } else {
            readyQueue.remove(Integer.valueOf(pid));
        }
        process.setState("blocked");
        if (!blocked.contains(pid)) {
            blocked.add(pid);
        }
        return true;
    }

    public boolean unblockProcess(int pid) {
        ensureActive();
        if (!blocked.remove(Integer.valueOf(pid))) {
            return false;
        }
        Process process = processes.get(pid);
        if (process == null) {
            return false;
        }
        process.setState("ready");
        readyQueue.add(pid);
        return true;
    }

    public Map<Integer, Process> getProcesses() {
        ensureActive();
        return processes;
    }

    public List<Integer> getReadyQueue() {
        ensureActive();
        return readyQueue;
    }

    public List<Integer> getBlocked() {
        ensureActive();
        return blocked;
    }

    public Integer getRunningPid() {
        ensureActive();
        return runningPid;
    }

    public int getNextPid() {
        ensureActive();
        return nextPid;
    }

    public int getTickCount() {
        ensureActive();
        return tickCount;
    }

    public String getStrategy() {
        ensureActive();
        return strategy;
    }

    public int getQuantum() {
        ensureActive();
        return quantum;
    }

    private void ensureActive() {
        if (strategy == null) {
            throw new IllegalStateException("El módulo de procesos ya fue detenido.");
        }
    }

    @Override
    protected String verbose() {
        return "ProcessManage: " + processes.size() + " procesos, estrategia "
            + strategy + ", tick " + tickCount + ".";
    }

    @Override
    protected void init() {
        ensureActive();
    }

    @Override
    protected void exit() {
        processes.clear();
        readyQueue.clear();
        blocked.clear();
        runningPid = null;
        quantumUsed = 0;
        tickCount = 0;
        strategy = null;
    }
}
