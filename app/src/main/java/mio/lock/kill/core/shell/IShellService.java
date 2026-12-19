package mio.lock.kill.core.shell;
import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;

public interface IShellService extends IInterface {
    
    String executeCommand(String command) throws RemoteException;
    
    abstract class Stub extends Binder implements IShellService {
        private static final String DESCRIPTOR = "mio.lock.kill.IShellService";
        private static final int TRANSACTION_executeCommand = 1;
        
        public Stub() {
            attachInterface(this, DESCRIPTOR);
        }
        
        public static IShellService asInterface(IBinder obj) {
            if (obj == null) return null;
            IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
            if (iin != null && iin instanceof IShellService) {
                return (IShellService) iin;
            }
            return new Proxy(obj);
        }
        
        @Override
        public IBinder asBinder() {
            return this;
        }
        
        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            switch (code) {
                case TRANSACTION_executeCommand: {
                    data.enforceInterface(DESCRIPTOR);
                    String command = data.readString();
                    String result = executeCommand(command);
                    reply.writeNoException();
                    reply.writeString(result);
                    return true;
                }
            }
            return super.onTransact(code, data, reply, flags);
        }
        
        private static class Proxy implements IShellService {
            private final IBinder remote;
            
            Proxy(IBinder remote) {
                this.remote = remote;
            }
            
            @Override
            public IBinder asBinder() {
                return remote;
            }
            
            @Override
            public String executeCommand(String command) throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    data.writeString(command);
                    remote.transact(TRANSACTION_executeCommand, data, reply, 0);
                    reply.readException();
                    return reply.readString();
                } finally {
                    data.recycle();
                    reply.recycle();
                }
            }
        }
    }
}