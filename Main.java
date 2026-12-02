
import microkernel.core.MicroKernel;
import microkernel.modules.fileManager.FilesManage;
import microkernel.modules.security_manage.SecurityManage;

public class Main {
    public static void main(String[] args) {
        MicroKernel kernel = new MicroKernel();
        FilesManage files = new FilesManage(kernel, 12, 24, 8, 2);
        SecurityManage security = new SecurityManage(kernel, "root", "12345678");
        kernel.load_modules(
            files, security
        );
        kernel.boot();
    }
}

 