package javaforce.pi;

import javaforce.api.pi.*;
import javaforce.ffm.*;

/** SPI.
 *
 * Provides access to read/write data on the SPI0 bus.
 *
 * @author pquiring
 */

public class SPI {
  private SPIAPI api;
  public static SPI getInstance() {
    return new SPI(SPIFFM.getInstance());
  }
  public SPI(SPIAPI api) {
    this.api = api;
  }
  public boolean open(int speed) {
    return api.spiOpen(speed);
  }
  public boolean close() {
    return api.spiClose();
  }
  public boolean write_read(byte[] data) {
    return api.spiWriteRead(data, data.length);
  }
}
