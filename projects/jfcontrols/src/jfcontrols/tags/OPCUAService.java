package jfcontrols.tags;

import java.util.*;

import javaforce.controls.*;
import javaforce.controls.opcua.*;
import javaforce.*;

/** OPCUAService.
 *
 * @author pquiring
 */

public class OPCUAService {
  private static OPCUAServer server;
  private static ArrayList<Register> registers = new ArrayList<>();

  private static class Register {
    public String name;
    public PLC plc;
    public TagGroup group;
  }

  public static void start() {
    OPCUAServer.debug = true;
    server = new OPCUAServer();
    server.start();
    //register early PLCs
    for(Register reg : registers) {
      addPLC(reg.name, reg.plc, reg.group);
    }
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
      //delay registration until server is active
      Register reg = new Register();
      reg.name = name;
      reg.plc = plc;
      reg.group = group;
      registers.add(reg);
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
