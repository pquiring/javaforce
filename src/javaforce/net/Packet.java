package javaforce.net;

import java.io.*;
import java.util.*;
import java.nio.*;

import javaforce.*;

/** Ethernet Packet.
 *
 * Supports read/write operations in little or big byte orders.
 *
 * @author pquiring
 */

public class Packet {

  private static int mtu = 1500;

  public Packet() {
    data = new byte[mtu];
  }
  public Packet(byte endian) {
    data = new byte[mtu];
    this.endian = endian;
  }
  public Packet(byte[] data) {
    this.data = data;
    this.length = data.length;
  }
  public Packet(byte[] data, byte endian) {
    this.data = data;
    this.length = data.length;
    this.endian = endian;
  }
  public Packet(byte[] data, int offset, int length) {
    this.data = data;
    this.offset = offset;
    this.length = length;
  }
  public Packet(byte[] data, int offset, int length, byte endian) {
    this.data = data;
    this.offset = offset;
    this.length = length;
    this.endian = endian;
  }
  /** Packet data. */
  public byte[] data;
  /** Packet offset. Read/write position. */
  public int offset;
  /** Packet length. How much data is in buffer (write length). */
  public int length;
  /** Packet Byte Order (default = B)
   * @see javaforce.Endian
   */
  public byte endian = Endian.B;

  /** Packet source host. */
  public String host;
  /** Packet source port. */
  public int port;

  /** Packet media stream. */
  public int stream;
  /** Packet media timestamp. */
  public long ts;
  /** Packet media key frame. */
  public boolean keyFrame;

  /** Reset offset to start reading packet. */
  public void resetRead() {
    offset = 0;
  }

  /** Reset offset to start writing packet. */
  public void resetWrite() {
    offset = 0;
    length = 0;
  }

  /** Reset for read/write operations. */
  public void reset() {
    offset = 0;
    length = 0;
  }

  /** Returns bytes available to read. */
  public int available() {
    return length - offset;
  }

  /** Grow or shrink data buffer to exact length.
   *
   * Data contents are preserved unless truncated.
   *
   * @param new_length = size of buffer
   * @param update_write_length = update write length to new buffer length
   *   write length is the amount of bytes stored in the buffer.
   */
  public void setLength(int new_length, boolean update_write_length) {
    byte[] new_data = new byte[new_length];
    int to_copy = data.length;
    if (data.length > new_data.length) {
      to_copy = new_data.length;
    }
    System.arraycopy(data, 0, new_data, 0, to_copy);
    data = new_data;
    if (update_write_length) {
      length = new_length;
    }
    if (offset > new_length) {
      offset = new_length;
    }
    if (length > new_length) {
      length = new_length;
    }
  }

  /** Grow data buffer if required to at least min_length.
   *
   * offset and length are not changed.
   */
  public void minLength(int min_length) {
    int data_length = data.length;
    while (data_length < min_length) {
      if (data_length < 2048) {
        data_length = 2048;
      } else {
        data_length <<= 1;
      }
    }
    if (data_length != data.length) {
      setLength(data_length, false);
    }
  }

  /** Set Packet Endian.
   * @param value = javaforce.Endian.*
   */
  public void setEndian(byte value) {
    if (value < Endian.min || value > Endian.max) return;
    endian = value;
  }

  /** Wrap Packet in java.nio.ByteBuffer. */
  public ByteBuffer wrap() {
    return ByteBuffer.wrap(data);
  }

  /** Wrap Packet in java.nio.ByteBuffer. */
  public ByteBuffer wrap(int length) {
    return ByteBuffer.wrap(data, 0, length);
  }

  /** Wrap Packet in java.nio.ByteBuffer. */
  public ByteBuffer wrap(int offset, int length) {
    return ByteBuffer.wrap(data, offset, length);
  }

  public byte peekByte() {
    return data[offset];
  }

  public byte readByte() throws Exception {
    if (offset >= length) throw new Exception("Buffer underflow");
    return data[offset++];
  }

  /** Read UTF8 char. */
  public char readChar() throws Exception {
    return (char)readByte();
  }

  public short readShort() throws Exception {
    if (offset + 2 > length) throw new Exception("Buffer underflow");
    short value;
    if (endian == Endian.B)
      value = (short)BE.getuint16(data, offset);
    else
      value = (short)LE.getuint16(data, offset);
    offset += 2;
    return value;
  }

  public int readInt() throws Exception {
    if (offset + 4 > length) throw new Exception("Buffer underflow");
    int value;
    if (endian == Endian.B)
      value = BE.getuint32(data, offset);
    else
      value = LE.getuint32(data, offset);
    offset += 4;
    return value;
  }

  public long readLong() throws Exception {
    if (offset + 8 > length) throw new Exception("Buffer underflow");
    long value;
    if (endian == Endian.B)
      value = BE.getuint64(data, offset);
    else
      value = LE.getuint64(data, offset);
    offset += 8;
    return value;
  }

  public void read(byte[] buf) throws Exception {
    read(buf, 0, buf.length);
  }

  public void read(byte[] buf, int buf_offset, int buf_length) throws Exception {
    if (offset + buf_length > length) throw new Exception("Buffer underflow");
    System.arraycopy(data, offset, buf, buf_offset, buf_length);
    offset += buf_length;
  }

  public String readString(int len) throws Exception {
    byte[] str = new byte[len];
    read(str);
    return new String(str);
  }

  public void writeByte(byte value) throws Exception {
    if (offset + 1 > data.length) throw new Exception("Buffer overflow");
    data[offset++] = value;
    if (offset > length) {
      length = offset;
    }
  }

  /** Write UTF8 char. */
  public void writeChar(char value) throws Exception {
    writeByte((byte)value);
  }

  public void writeShort(short value) throws Exception {
    if (offset + 2 > data.length) throw new Exception("Buffer overflow");
    if (endian == Endian.B)
      BE.setuint16(data, offset, value);
    else
      LE.setuint16(data, offset, value);
    offset += 2;
    if (offset > length) {
      length = offset;
    }
  }

  public void writeInt(int value) throws Exception {
    if (offset + 4 > data.length) throw new Exception("Buffer overflow");
    if (endian == Endian.B)
      BE.setuint32(data, offset, value);
    else
      LE.setuint32(data, offset, value);
    offset += 4;
    if (offset > length) {
      length = offset;
    }
  }

  public void writeInt24(int value) throws Exception {
    if (offset + 4 > data.length) throw new Exception("Buffer overflow");
    if (endian == Endian.B) {
      BE.setuint32(data, offset, value);
      System.arraycopy(data, offset + 1, data, offset, 3);
    } else {
      LE.setuint32(data, offset, value);
    }
    offset += 3;
    if (offset > length) {
      length = offset;
    }
  }

  public void writeLong(long value) throws Exception {
    if (offset + 8 > data.length) throw new Exception("Buffer overflow");
    if (endian == Endian.B)
      BE.setuint64(data, offset, value);
    else
      LE.setuint64(data, offset, value);
    offset += 8;
    if (offset > length) {
      length = offset;
    }
  }

  public void write(byte[] buf) throws Exception {
    write(buf, 0, buf.length);
  }

  public void write(byte[] buf, int buf_offset, int buf_length) throws Exception {
    if (offset + buf_length > data.length) throw new Exception("Buffer overflow");
    System.arraycopy(buf, buf_offset, data, offset, buf_length);
    offset += buf_length;
    if (offset > length) {
      length = offset;
    }
  }

  public void writeString(String str) throws Exception {
    write(str.getBytes());
  }

  public static void setDefaultMTU(int mtu) {
    if (mtu < 1500 || mtu > 65536) return;
    Packet.mtu = mtu;
  }

  public byte[] toByteArray() {
    if (length == data.length) {
      return data;
    }
    return Arrays.copyOf(data, length);
  }

  public void toFile(String filename) {
    try {
      FileOutputStream fos = new FileOutputStream(filename);
      fos.write(data, 0, length);
      fos.close();
    } catch (Exception e) {
      JFLog.log(e);
    }
  }

  public String toString() {
    return "Packet:{data:" + data + ",offset:" + offset + ",length:" + length + "}";
  }
}
