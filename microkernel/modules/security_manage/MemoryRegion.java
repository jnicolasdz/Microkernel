package microkernel.modules.security_manage;

public class MemoryRegion {
        public  final long startAddress;
        public  final long endAddress;

        public MemoryRegion(long startAddress, long endAddress) {
            this.startAddress = startAddress;
            this.endAddress = endAddress;
        }
    }
