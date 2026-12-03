package jfcontrols.tags;

import javaforce.controls.*;
import javaforce.controls.opcua.*;
import javaforce.*;

/** OPCUAService.
 *
 * @author pquiring
 */

public class OPCUAService {
  private static OPCUAServer server;

  public static void start() {
    OPCUAServer.debug = true;
    server = new OPCUAServer();
    server.start();
    //load all RemoteControllers
    RemoteControllers.start();
  }

  public static void stop() {
    if (server != null) {
      server.stop();
      server = null;
    }
  }

  public static void addPLC(String name, PLC plc, TagGroup group) {
    if (server != null) {
      JFLog.log("OPCUAService:registerPLC:" + name);
      if (server.hasPLC(name)) {
        JFLog.log("OPCUAService:Error:registerPLC twice:" + name);
      } else {
        server.registerPLC(name, plc, group);
      }
    } else {
      JFLog.log("OPCUAService:Error:registerPLC but server not active");
    }
  }

  public static void removePLC(String name) {
    if (server != null) {
      JFLog.log("OPCUAService:unregisterPLC:" + name);
      if (server.hasPLC(name)) {
        server.unregisterPLC(name);
      } else {
        JFLog.log("OPCUAService:Error:unregisterPLC not found:" + name);
      }
    } else {
      JFLog.log("OPCUAService:Error:unregisterPLC but server not active");
    }
  }
}
