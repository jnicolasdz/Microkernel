package microkernel.modules.IOManage;

import java.time.Instant;

public final class Interrupt {

    private final long sequence;
    private final Instant timestamp;
    private final String source;
    private final String type;
    private final String details;

    Interrupt(long sequence, String source, String type, String details) {
        this.sequence = sequence;
        this.timestamp = Instant.now();
        this.source = source;
        this.type = type;
        this.details = details;
    }

    public long getSequence() {
        return sequence;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public String getSource() {
        return source;
    }

    public String getType() {
        return type;
    }

    public String getDetails() {
        return details;
    }
}
