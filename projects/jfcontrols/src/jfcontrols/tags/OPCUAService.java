package jfcontrols.tags;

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
}
