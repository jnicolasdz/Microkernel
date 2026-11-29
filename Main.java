
import microkernel.core.MicroKernel;
import microkernel.modules.fileManager.FilesManage;

public class Main {
    public static void main(String[] args) {
        MicroKernel kernel = new MicroKernel();
        FilesManage files = new FilesManage(kernel, 12, 24, 8, 2);
        kernel.load_modules(
            files
        );
        kernel.boot();
    }
}

 