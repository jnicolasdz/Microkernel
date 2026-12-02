package microkernel.modules.security_manage;
import java.time.Instant;

public class AuditEvent {
        private final Instant timestamp;
        private final String action;
        private final String actor;
        private final String resource;
        private final boolean allowed;
        private final String details;

        public AuditEvent(
            Instant timestamp, String action, String actor, String resource,
            boolean allowed, String details
        ) {
            this.timestamp = timestamp;
            this.action = action;
            this.actor = actor;
            this.resource = resource;
            this.allowed = allowed;
            this.details = details;
        }

        public Instant getTimestamp() { return timestamp; }
        public String getAction() { return action; }
        public String getActor() { return actor; }
        public String getResource() { return resource; }
        public boolean isAllowed() { return allowed; }
        public String getDetails() { return details; }
    }