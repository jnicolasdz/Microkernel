package microkernel.modules.process_manage;

/** Resultado producido por cada tick del planificador. */
public class ScheduleResult {
    private final Process process;
    private final String result;
    private final boolean contextSwitch;

    public ScheduleResult(Process process, String result) {
        this(process, result, false);
    }

    public ScheduleResult(Process process, String result, boolean contextSwitch) {
        this.process = process;
        this.result = result;
        this.contextSwitch = contextSwitch;
    }

    public Process getProcess() { return process; }
    public String getResult() { return result; }
    public boolean isContextSwitch() { return contextSwitch; }
}
