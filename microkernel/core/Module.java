package microkernel.core;
public abstract class Module<T extends Module<T>> {

    protected final MicroKernel kernel;

    protected Module(MicroKernel kernel) {
        this.kernel = kernel;
    }

    protected abstract String verbose();
    protected abstract void init();
    protected abstract void exit();
}

