package microkernel.core;
import java.util.HashMap;
import java.util.Map;

public class MicroKernel {

    private final Map<Class<?>, Module<?>> modules;

    public MicroKernel() {
        this.modules = new HashMap<>();
    }

    public void load_modules(Module<?>... modules) {
        for (Module<?> module : modules) {
            this.load_module(module);
        }
    }

    public void drop_modules(Module<?>... modules) {
        for (Module<?> module : modules) {
            this.drop_module(module);
        }
    }

    private void load_module(Module<?> module) {
        Module<?> previous = modules.putIfAbsent(module.getClass(), module);
        
        if (previous != null) {
            throw new IllegalStateException(
                "Ya existe un módulo de tipo " + module.getClass().getSimpleName());
        }
    }
    
    @SuppressWarnings("unchecked")
    private void drop_module(Module<?> module) {
        this.invoke_module(module.getClass()).exit();
        modules.remove(module.getClass(), module);
    }

    public <M extends Module<M>> M invoke_module(Class<M> type) {
        return type.cast(modules.get(type));
    }

    public void boot() {
        for (Module<?> module : modules.values()) {
            module.init();
        }
    }

}
