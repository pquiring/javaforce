package javaforce.tests;

import java.util.*;

import javaforce.*;
import javaforce.ffm.*;
import javaforce.ipc.*;
import javaforce.ipc.transport.*;

/** Test IPC (DBus)
 *
 * @author pquiring
 */

public class TestIPC {

  private static boolean debug = false;
  private static boolean debug_callback = false;

  private static boolean use_tcp = false;
  private static int tcp_port = 8001;

  public static void main(String[] args) {
    if (args.length == 0) {
      System.out.println("usage:TestIPC {server | client} [options]");
      System.out.println(" client options : [--threads=#] [--delay=#]");
      return;
    }
    switch (args[0]) {
      case "server": server(); break;
      case "client": client(args); break;
      default: System.out.println("Unknown option:" + args[0]);
    }
  }
  private static void server() {
    DBusTransport transport;
    try {
      if (use_tcp) {
        transport = new TCPTransport(tcp_port);
      } else {
        transport = DBus.createTransport();
      }
      TestEndPoint ep = new TestEndPoint("javaforce.TestIPC.Server");
      IPC ipc = new DBus(ep, transport);
      ep.setIPC(ipc);
      if (!ipc.connect()) {
        JFLog.log("IPC.connect() failed");
        return;
      }
      while (true) {
        JF.sleep(1000);
      }
    } catch (Exception e) {
      JFLog.log(e);
    }
  }

  private static long success = 0;
  private static long error = 0;

  private static void client(String[] args) {
    int threads = 1;
    int delay = 1000;
    for(String arg : args) {
      if (arg.startsWith("--threads=")) {
        threads = Integer.valueOf(arg.substring(10));
      } else if (arg.startsWith("--delay=")) {
        delay = Integer.valueOf(arg.substring(8));
      }
    }
    for(int a=0;a<threads;a++) {
      Client client = new Client(delay);
      client.start();
    }
    while (true) {
      JF.sleep(1000);
      System.out.print(String.format("\rsuccess = %d : error = %d", success, error));
    }
  }

  private static class Client extends Thread {
    private int delay;
    private Random r = new Random();
    private IPC ipc;
    private TestEndPoint ep;
    public Client(int delay) {
      this.delay = delay;
    }
    public void run() {
      DBusTransport transport;
      try {
        if (use_tcp) {
          transport = new TCPTransport(tcp_port);
        } else {
          transport = DBus.createTransport();
        }
        ep = new TestEndPoint(null);
        ipc = new DBus(ep, transport);
        if (!ipc.connect()) {
          JFLog.log("IPC.connect() failed");
          return;
        }
        ep.setIPC(ipc);
        while (true) {
          try {
            ping();
            modify();
            process();
            getString();
          } catch (Exception e) {
            JFLog.log(e);
          }
          JF.sleep(delay);
        }
      } catch (Exception e) {
        JFLog.log(e);
      }
    }
    /** Test pinging server. */
    public void ping() throws Exception {
      int value = r.nextInt();
      if (debug) JFLog.log(String.format("ping(0x%x)", value));
      Object result = ipc.invoke("javaforce.TestIPC.Server", "ping", value);
      if (result == null) {
        if (debug) JFLog.log("result == null");
        error++;
      } else {
        if (debug) JFLog.log("result = " + result);
        success++;
      }
    }
    /** Test sending/receiving byte array. */
    public void modify() throws Exception {
      byte[] data = new byte[3];
      data[0] = 0x11;
      data[1] = 0x22;
      data[2] = 0x33;
      if (debug) JFLog.log(String.format("modify(byte[] {%x %x %x})", data[0], data[1], data[2]));
      byte[] result = (byte[])ipc.invoke("javaforce.TestIPC.Server", "modify", data);
      if (result == null) {
        if (debug) JFLog.log("result == null");
        error++;
      } else {
        if (debug) JFLog.log(String.format("result = %x %x %x", result[0], result[1], result[2]));
        success++;
      }
    }
    private static final int callbacks = 3;
    /** Test long process on server with callbacks. */
    public void process() throws Exception {
      ep.callback_count = 0;
      Object result = ipc.invoke("javaforce.TestIPC.Server", "process", ipc.getBusName(), callbacks);
      if (result == null) {
        if (debug) JFLog.log("result == null");
        error++;
      } else {
        if (ep.callback_count != callbacks) {
          if (debug) JFLog.log("callback_count != " + callbacks);
          error++;
        } else {
          if (debug) JFLog.log("result = " + result);
          success++;
        }
      }
    }
    public void getString() throws Exception {
      Object result = ipc.invoke("javaforce.TestIPC.Server", "getString");
    }
  }

  public static class TestEndPoint implements EndPoint {
    public TestEndPoint(String name) {
      this.name = name;
      dispatcher = new Dispatcher(new Methods());
    }

    private String name;
    private Dispatcher dispatcher;
    private IPC ipc;

    public int callback_count;

    public String getEndPointName() {
      return name;
    }

    public Object dispatch(String object, String iface, String method, Object[] args) throws Exception {
      return dispatcher.dispatch(object, iface, method, args);
    }

    public void setIPC(IPC ipc) {
      this.ipc = ipc;
    }

    public class Methods {
      /** ping */
      public boolean ping(int value) {
        if (debug) JFLog.log(String.format("ping(0x%x)", value));
        return true;
      }
      /** Modifies the byte array and returns it. */
      public byte[] modify(byte[] data) {
        if (debug) JFLog.log(String.format("modify(byte[] {%x %x %x})", data[0], data[1], data[2]));
        data[0] = 0x44;
        data[1] = 0x55;
        data[2] = 0x66;
        return data;
      }
      /** Process is a long process that will call callback() on the caller.
       * This method MUST return before the timeout occurs on the caller
       * or the caller will generate an exception
       * and will not receive the return value (default = 30 seconds).
       */
      public boolean process(String name, int cnt) {
        if (ipc != null) {
          for(int a=0;a<cnt;a++) {
            try {
              ipc.invoke(name, "callback", "count=" + a);
            } catch (Exception e) {
              JFLog.log(e);
            }
          }
        }
        return true;
      }
      /** callback to the caller from process() */
      public boolean callback(String value) {
        if (debug_callback) JFLog.log("callback:" + value);
        callback_count++;
        return true;
      }
      private StringBuilder str = new StringBuilder();
      /** Returns String that grows with each call. */
      public String getString() {
        if (str.length() >= 1024 * 1024) {
          str.setLength(0);
        }
        str.append("0123456789abcdef");
        return str.toString();
      }
    }
  }
}
