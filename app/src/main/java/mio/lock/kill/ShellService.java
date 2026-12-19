package mio.lock.kill;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.os.RemoteException;
import mio.lock.kill.core.shell.IShellService;
import mio.lock.kill.ui.common.viewmodel.log.Log;

import java.io.BufferedReader;
import java.io.InputStreamReader;

public class ShellService extends Service {
    private static final String TAG = "ShellService";
    
    // 手动实现 Binder（替代 AIDL）
    private final IShellService.Stub binder = new IShellService.Stub() {
        @Override
        public String executeCommand(String command) throws RemoteException {
            return runCommand(command);
        }
    };
    
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }
    
    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "ShellService onCreate");
    }
    
    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "ShellService onDestroy");
    }
    
    private String runCommand(String command) {
        StringBuilder output = new StringBuilder();
        try {
            Process process = Runtime.getRuntime().exec(new String[]{"sh", "-c", command});
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            BufferedReader errorReader = new BufferedReader(new InputStreamReader(process.getErrorStream()));
            
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append("\n");
            }
            while ((line = errorReader.readLine()) != null) {
                output.append("ERROR: ").append(line).append("\n");
            }
            
            process.waitFor();
            reader.close();
            errorReader.close();
        } catch (Exception e) {
            output.append("Error: ").append(e.getMessage());
        }
        return output.toString().trim();
    }
}