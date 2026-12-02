package javaforce.controls;

/** Unique ID for PLC.
 *
 * @author pquiring
 */

public class PLCID {
  public String type;
  public String host;

  public PLCID() {}

  public PLCID(String type, String host) {
    this.type = type;
    this.host = host;
  }

  public boolean equals(PLCID other) {
    if (!other.type.equals(type)) return false;
    if (!other.host.equals(host)) return false;
    return true;
  }

  public String toString() {
    return type + ":" + host;
  }
}
