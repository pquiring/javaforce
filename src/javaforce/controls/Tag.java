package javaforce.controls;

import java.util.*;

import javaforce.*;

/** PLC Tag.
 *
 * @author pquiring
 */

public class Tag {
  /** Tag name. */
  public String tag;
  /** Size of tag. See TagType. */
  public int size;
  /** PLCID tag belongs to (optional). */
  public PLCID plcid;
  /** Color of tag (for reporting). */
  public int color;
  /** int min/max values (for reporting). */
  public int min, max;
  /** float min/max values (for reporting). */
  public float fmin, fmax;
  /** User defined description. */
  public String desc;

  public Tag() {}
  public Tag(PLCID plcid) {
    this.plcid = plcid;
  }
  public Tag(PLCID plcid, String tag, int size) {
    this.plcid = plcid;
    this.tag = tag;
    this.size = size;
  }

  /** Tag value. */
  private byte[] value = new byte[0];
  private TagListener listener;
  private HashMap<String, Object> user = new HashMap<String, Object>();

  /** Get user data. */
  public Object getData(String key) {
    return user.get(key);
  }

  /** Set user data. */
  public void setData(String key, Object value) {
    user.put(key, value);
  }

  /** Set tag name and size. */
  public void setTag(String tag, int size) {
    this.tag = tag;
    this.size = size;
  }

  /** Set tag name and size. */
  public void setTag(PLCID plcid, String tag, int size) {
    this.plcid = plcid;
    this.tag = tag;
    this.size = size;
  }

  public PLCID getPLCID() {
    return plcid;
  }

  public void setPLCID(PLCID plcid) {
    this.plcid = plcid;
  }

  public boolean isValid() {
    if (size == TagType.unknown) return false;
    return true;
  }

  /** Returns true if data type is float32 or float64 */
  public boolean isFloat() {
    return size == TagType.float32 || size == TagType.float64;
  }

  /** Returns # of bytes tag uses. */
  public int getSize() {
    switch (size) {
      case TagType.bit: return 1;
      case TagType.int8: return 1;
      case TagType.int16: return 2;
      case TagType.int32: return 4;
      case TagType.int64: return 8;
      case TagType.uint8: return 1;
      case TagType.uint16: return 2;
      case TagType.uint32: return 4;
      case TagType.uint64: return 8;
      case TagType.float32: return 4;
      case TagType.float64: return 8;
    }
    return 0;
  }

  public void setListener(TagListener listener) {
    this.listener = listener;
  }

  public String getmin() {
    if (isFloat()) {
      return Float.toString(fmin);
    } else {
      return Integer.toString(min);
    }
  }

  public String getmax() {
    if (isFloat()) {
      return Float.toString(fmax);
    } else {
      return Integer.toString(max);
    }
  }

  /** Returns last value read(). */
  public byte[] getValue() {
    return value;
  }

  /** Return value as String. */
  public String getString() {
    if (value == null || value.length == 0) return null;
    switch (size) {
      case TagType.bit: return value[0] != 0 ? "true" : "false";
      case TagType.uint8:
      case TagType.int8: return Integer.toString(LE.getuint8(value, 0));
      case TagType.uint16:
      case TagType.int16: return Integer.toString(LE.getuint16(value, 0));
      case TagType.uint32:
      case TagType.int32: return Integer.toString(LE.getuint32(value, 0));
      case TagType.uint64:
      case TagType.int64: return Long.toString(LE.getuint64(value, 0));
      case TagType.float32: return Float.toString(LE.getfloat(value, 0));
      case TagType.float64: return Double.toString(LE.getdouble(value, 0));
    }
    return null;
  }

  /** Set value from String. */
  public boolean setString(PLC plc, String new_string) {
    int length = getSize();
    byte[] new_value = new byte[length];
    switch (size) {
      case TagType.bit: value[0] = (byte)(new_string.equals("true") ? 1 : 0);
      case TagType.uint8:
      case TagType.int8: LE.setuint8(value, 0, Integer.valueOf(new_string));
      case TagType.uint16:
      case TagType.int16: LE.setuint16(value, 0, Integer.valueOf(new_string));
      case TagType.uint32:
      case TagType.int32: LE.setuint32(value, 0, Integer.valueOf(new_string));
      case TagType.uint64:
      case TagType.int64: LE.setuint64(value, 0, Long.valueOf(new_string));
      case TagType.float32: LE.setfloat(value, 0, Float.valueOf(new_string));
      case TagType.float64: LE.setdouble(value, 0, Double.valueOf(new_string));
    }
    if (plc.isBE() && length > 1) {
      new_value = swap_byte_order(new_value);
    }
    return write(plc, new_value);
  }

  private byte[] swap_byte_order(byte[] in) {
    int length = in.length;
    byte[] swap = new byte[length];
    for(int b=0;b<length;b++) {
      swap[b] = value[length - b - 1];
    }
    return swap;
  }

  /** Reads value from PLC. */
  public byte[] read(PLC plc) {
    value = plc.readTag(tag);
    if (value == null) return null;
    if (plc.isBE() && getSize() > 1) {
      value = swap_byte_order(value);
    }
    return value;
  }

  /** Writes value to PLC. */
  public boolean write(PLC plc, byte[] value) {
    return plc.writeTag(tag, value);
  }

  public String toString() {
    return tag;
  }
}
