package javaforce.api.pi;

import javaforce.ffm.*;

/** Raspberry PI SPI native API
 *
 * @author pquiring
 */

public interface SPIAPI {

  public static SPIAPI getInstance() {
    return SPIFFM.getInstance();
  }

  public boolean spiOpen(int speed);
  public boolean spiClose();
  public boolean spiWriteRead(byte[] data, int length);
}
