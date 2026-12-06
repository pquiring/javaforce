package javaforce.windows;

import java.io.*;

/** Windows.
 *
 * @author pquiring
 */

public class Windows {
  /** Returns Windows version. */
  public static String getVersion() {
    //this only returns "10.0"
    return System.getProperty("os.version");
  }

  /** Returns if Windows supports unix sockets.
   *
   * Requires : Win10 17063+, Win11, Windows Server 2016 or better.
   */
  public static boolean supportsUnixSockets() {
    String driver = System.getenv("windir") + "/system32/drivers/afunix.sys";
    return new File(driver).exists();
  }
}
