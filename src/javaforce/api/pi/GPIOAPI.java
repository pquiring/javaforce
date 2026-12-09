package javaforce.api.pi;

import javaforce.ffm.*;

/** Raspberry PI GPIO native API.
 *
 * @author pquiring
 */

public interface GPIOAPI {

  public static GPIOAPI getInstance() {
    return GPIOFFM.getInstance();
  }

  public boolean gpioSetup(int addr);
  public boolean gpioConfigOutput(int idx);
  public boolean gpioConfigInput(int idx);
  public boolean gpioWrite(int idx, boolean state);
  public boolean gpioRead(int idx);
}
