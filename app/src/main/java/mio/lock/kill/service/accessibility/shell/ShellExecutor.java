package mio.lock.kill.service.accessibility.shell;

public interface ShellExecutor {


    String exec(String command);
    boolean isAvailable();
}