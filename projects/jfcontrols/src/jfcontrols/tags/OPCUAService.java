package jfcontrols.tags;

import javaforce.controls.*;
import javaforce.controls.opcua.*;

/** OPCUAService.
 *
 * @author pquiring
 */

public class OPCUAService {
  private static OPCUAServer server;

  public static void start() {
    server = new OPCUAServer();
    server.start();
  }

  public static void stop() {
    if (server != null) {
      server.stop();
      server = null;
    }
  }

  public static void addPLC(String name, PLC plc) {
    if (server != null) {
      server.registerPLC(name, plc);
    }
  }

  public static void removePLC(String name) {
    if (server != null) {
      server.unregisterPLC(name);
    }
  }
}
