package javaforce.service;

import java.net.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.util.*;
import java.util.concurrent.*;

import javaforce.*;
import javaforce.net.*;

/** DBus Server.
 *
 * Linux : Not required (already present)
 *
 * Windows : Required for IPC support over unix sockets.
 *   - requires Win10 1803 or Windows Server 2016 or better.
 *   - process account requires read/write access to %ProgramData%\JavaForce
 *     or you'll get connection failures
 *
 * MacOS : could be implemented.
 *
 * Notes:
 *  - does not support user session servers
 *
 * @author pquiring
 */

public class DBusServer {
  private static DBusServer dbus_server;
  private Server server;
  private static String sys_path;
  private static final long max_packet_size = 32 * JF.MB;
  private static boolean debug = false;
  private boolean active;
  private Object clients_lock = new Object();
  private ArrayList<Client> clients = new ArrayList<>();
  private Object watches_lock = new Object();
  private ArrayList<Watch> watches = new ArrayList<>();
  private Object r_lock = new Object();
  private Random r = new Random();

  public static void serviceStart(String[] args) {
    if (dbus_server != null) return;
    dbus_server = new DBusServer();
    dbus_server.start();
  }

  public static void serviceStop() {
    if (dbus_server == null) return;
    dbus_server.stop();
  }

  public void start() {
    if (server != null) return;
    server = new Server();
    server.start();
  }

  public void stop() {
    server.cancel();
  }

  private class Server extends Thread {
    private ServerSocketChannel ssc;
    private ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();
    public void run() {
      active = true;
      try {
        JFLog.append(JF.getLogPath() + "/jfdbus-server.log", false);
        JFLog.setRetention(30);
        JFLog.log("jfDBus-Server starting...");
        if (JF.isLinux() || JF.isMac()) {
          sys_path = "/var/run/dbus/system_bus_socket";
        } else if (JF.isWindows()) {
          String programdata = System.getenv("ProgramData").replaceAll("\\\\", "/");
          sys_path = programdata + "/javaforce/system_bus_socket";
        }
        new File(sys_path).delete();
        UnixDomainSocketAddress addr = UnixDomainSocketAddress.of(sys_path);
        ssc = ServerSocketChannel.open(StandardProtocolFamily.UNIX);
        ssc.bind(addr);
        while (active) {
          SocketChannel sc = ssc.accept();
          Client client = new Client(sc);
          threads.submit(client);
        }
        new File(sys_path).delete();
        JFLog.log("jfDBus-Server stoping...");
      } catch (Exception e) {
        JFLog.log(e);
      }
    }
    public void cancel() {
      if (!active) return;
      active = false;
      if (ssc != null) {
        try { ssc.close(); } catch (Exception e) {}
      }
      for(Client client : clients) {
        client.stop();
      }
    }
  }

  private Client getClient(String path) {
    synchronized (clients_lock) {
      for(Client client : clients) {
        if (client.path == null) continue;
        if (client.path.equals(path)) {
          return client;
        }
      }
    }
    return null;
  }

  private String genUniqueName() {
    synchronized (r_lock) {
      return ":" + System.currentTimeMillis() + "." + r.nextInt(0xff);
    }
  }

  private byte[] genStringBody(String str) {
    int strlen = str.length();
    byte[] body = new byte[4 + strlen + 1];
    LE.setuint32(body, 0, strlen);
    System.arraycopy(str.getBytes(), 0, body, 4, strlen);
    //null
    return body;
  }

  private static final String DBusMessageBus = "org.freedesktop.DBus";

  //Message Types
  private static final byte MSG_CALL = 0x01;
  private static final byte MSG_RETURN = 0x02;
  private static final byte MSG_ERROR = 0x03;
  private static final byte MSG_SIGNAL = 0x04;

  // Field Types                                         CALL RETURN ERROR SIGNAL Example (R=required O=optional)
  private static final byte FIELD_OBJECT       = 0x01;  // R                 R     /path/to/object
  private static final byte FIELD_INTERFACE    = 0x02;  // O                 R     com.example.InterfaceName
  private static final byte FIELD_MEMBER       = 0x03;  // R                 R     MethodName
  private static final byte FIELD_ERROR_MSG    = 0x04;  //             R           Error msg
  private static final byte FIELD_REPLY_SERIAL = 0x05;  //      R      R           Serial # from method_call
  //6-9 = optional
  private static final byte FIELD_DEST         = 0x06;  //                         Unique dest ID (message bus)
  private static final byte FIELD_SENDER       = 0x07;  //                         Unique sender ID (message bus)
  private static final byte FIELD_SIGNATURE    = 0x08;  // O    O            O     If omitted assumes body.length = 0 (no args)
  private static final byte FIELD_FD           = 0x09;  //                         # of fd (not used)

  private static final String[] field_names = {
    "NULL",
    "OBJECT",
    "INTERFACE",
    "MEMBER",
    "ERROR",
    "REPLY_SERIAL",
    "DEST",
    "SENDER",
    "SIGNATURE",
    "FD"
  };

  private class Client implements Runnable {
    private Object write_lock = new Object();
    private SocketChannel client;
    private Packet packet = new Packet(Endian.L);
    private byte[] body;
    private ArrayList<Field> fields = new ArrayList<>();

    public String path;

    public Client(SocketChannel client) {
      this.client = client;
    }
    //header fields
    private byte msg_endian;
    private byte msg_type;
    private byte msg_flags;
    private byte msg_ver;
    private int msg_body_length;
    private int msg_serial;
    public void run() {
      synchronized (clients_lock) {
        clients.add(this);
      }
      try {
        if (true) {
          packet.reset();
          //read init SASL connection string = \0AUTH EXTERNAL xxyyzz\r\n
          //where xxyyzz = hex value in string of user id (not used)
          int read = client.read(packet.wrap());
          if (read < 16) throw new Exception("init read failed");
          packet.length = read;
          if (packet.readByte() != 0) throw new Exception("init:null not found");
          if (!packet.readString(14).equals("AUTH EXTERNAL ")) throw new Exception("init:AUTH EXTERNAL not found");
          //userid ignored
          if (!new String(packet.data, read - 2, 2).equals("\r\n")) throw new Exception("init:eol not found");
          client.write(ByteBuffer.wrap("OK\r\n".getBytes()));
        }
        if (true) {
          packet.reset();
          //read BEGIN\r\n
          int read = client.read(packet.wrap(7));
          if (read != 7) throw new Exception("begin read failed:" + read);
          packet.length = read;
          if (!packet.readString(7).equals("BEGIN\r\n")) throw new Exception("init:BEGIN\r\n not found");
        }
        //assign unique path
        path = genUniqueName();
        while (active) {
          packet.reset();
          //read request header (16 bytes)
          {
            int read = client.read(packet.wrap(16));
            if (read != 16) throw new Exception("read header failed");
            packet.length = 16;
          }
          msg_endian = packet.readByte();
          msg_type = packet.readByte();
          msg_flags = packet.readByte();
          msg_ver = packet.readByte();
          msg_body_length = packet.readInt();
          msg_serial = packet.readInt();
          int fields_size = packet.readInt();

          if (debug) {
            JFLog.log(path + "\r\nfield_size=" + fields_size + ",body_length=" + msg_body_length);
          }

          int length = fields_size;
          //add padding to 8 bytes
          int padding = (8 - (length % 8)) & 0x7;
          length += padding;
          //add body length
          length += msg_body_length;

          if (length > max_packet_size) {
            throw new Exception("DBusServer:packet too large");
          }

          packet.reset();
          int packet_length = 16 + length;
          if (packet.data.length < packet_length) {
            JFLog.log(path + "\r\nminLength:" + packet_length);
            packet.minLength(packet_length);
          }

          int to_read = length;
          int total_read = 0;

          //read entire packet
          while (total_read < to_read) {
            int read = client.read(packet.wrap(total_read, to_read));
            if (read <= 0) throw new Exception("read failed");
            total_read += read;
            to_read -= read;
            packet.length += read;
          }
          int field_end = packet.offset + fields_size;

          //read fields
          fields.clear();
          while (packet.offset < field_end) {
            Field field = new Field();
            fields.add(field);
            ralign(8);  //each field is a struct that is aligned to 8 bytes

            //read field type
            field.type = packet.readByte();
            //read variant {sign + value}
            field.sign = read_sign();
            switch (field.type) {
              case FIELD_OBJECT:
                if (!field.sign.equals("o")) {
                  throw new Exception("field:mismatch type:o != " + field.sign);
                }
                field.value = read_String();
                break;
              case FIELD_INTERFACE:
              case FIELD_MEMBER:
              case FIELD_ERROR_MSG:
              case FIELD_DEST:
              case FIELD_SENDER:
                if (!field.sign.equals("s")) {
                  throw new Exception("field:mismatch type:s != " + field.sign);
                }
                field.value = read_String();
                break;
              case FIELD_SIGNATURE:
                if (!field.sign.equals("g")) {
                  throw new Exception("field:mismatch type:g != " + field.sign);
                }
                field.value = read_sign();
                break;
              case FIELD_REPLY_SERIAL:
              case FIELD_FD:
                if (!field.sign.equals("u")) {
                  throw new Exception("field:mismatch type:u != " + field.sign);
                }
                field.value = packet.readInt();
                break;
              default:
                throw new Exception("bad field:" + field.type);
            }
          }

          //read body
          ralign(8);
          body = new byte[msg_body_length];
          packet.read(body);

          //process msg
          switch (msg_type) {
            case MSG_CALL: msg_call(null); break;
            case MSG_RETURN: msg_call(null); break;
            case MSG_ERROR: msg_call(null); break;
            case MSG_SIGNAL: msg_signal(); break;
            default: throw new Exception("Unknown msg:" + msg_type);
          }
        }
      } catch (Exception e) {
        JFLog.log("Exception on client:" + path);
        JFLog.log(e);
      }
      synchronized (clients_lock) {
        clients.remove(this);
        synchronized (watches_lock) {
          Watch[] watch_list = watches.toArray(new Watch[0]);
          for(Watch watch : watch_list) {
            if (watch.client == this) {
              watches.remove(watch);
            }
          }
        }
      }
    }
    public void stop() {
      if (client != null) {
        try { client.close(); } catch (Exception e) {}
        client = null;
      }
    }
    /** Align read buffer position to data type size. */
    private void ralign(int size) {
      int align = packet.offset & (size-1);
      if (align == 0) return;
      int pad = size - align;
      packet.offset += pad;
    }
    /** Check for read buffer underflow. */
    private void rcheck(int size) throws Exception {
      if (packet.offset + size > packet.length) throw new Exception("buffer underflow");
    }
    private String read_String() throws Exception {
      int strlen = packet.readInt();
      int start = packet.offset - 4;
      rcheck(strlen + 1);  //+1 for null
      String str = new String(packet.data, packet.offset, strlen);
      packet.offset += strlen;
      packet.offset++;  //null
      return str;
    }
    private String read_sign() throws Exception {
      int strlen = packet.readByte() & 0xff;
      if (strlen == 0) throw new Exception("DBusServer:Invalid zero-length sign @ " + packet.offset);
      rcheck(strlen + 1);  //+1 for null
      String str = new String(packet.data, packet.offset, strlen);
      packet.offset += strlen;
      packet.offset++;  //null
      return str;
    }
    /** Align write buffer position to data type size. */
    private void walign(int size) throws Exception {
      int align = packet.length & (size-1);
      if (align == 0) return;
      int pad = size - align;
      for(int i=0;i<pad;i++) {
        packet.writeByte((byte)0);
      }
    }
    private void write_sign(String sign) throws Exception {
      packet.writeByte((byte)sign.length());
      packet.writeString(sign);
      packet.writeByte((byte)0);  //null
    }
    private void msg_call(Client client_dest) throws Exception {
      Field dest = null;
      Field sign = null;
      Field member = null;
      for(Field field : fields) {
        switch (field.type) {
          case FIELD_DEST: {
            dest = field;
            break;
          }
          case FIELD_SIGNATURE: {
            sign = field;
            break;
          }
          case FIELD_MEMBER: {
            member = field;
            if (debug) {
              JFLog.log("member=" + field.value.toString());
            }
            break;
          }
        }
      }
      if (dest == null) throw new Exception("CALL:no DEST");
      Field sender = new Field();
      sender.type = FIELD_SENDER;
      sender.sign = "s";
      sender.value = path;
      fields.add(sender);
      String dest_str = dest.value.toString();
      Field reply = null;
      if (dest_str.equals(DBusMessageBus)) {
        //server acts as DBusMessageBus
        sender.value = sys_path;
        client_dest = this;
        reply = new Field();
        reply.type = FIELD_REPLY_SERIAL;
        reply.sign = "u";
        reply.value = msg_serial;
        fields.add(reply);
        if (member == null) {
          //send ERROR back to client:member unknown
          msg_type = MSG_ERROR;
          sign.value = "s";
          body = genStringBody("Error:member not specified");
        } else {
          switch (member.value.toString()) {
            case "Hello": {
              msg_type = MSG_RETURN;
              //Hello has no arguments so field SIGNATURE MUST be omitted
              if (sign == null) {
                sign = new Field();
                sign.type = FIELD_SIGNATURE;
                sign.sign = "g";
                sign.value = "s";
                fields.add(sign);
              }
              body = genStringBody(path);
              break;
            }
            case "RequestName": {
              //body = s{name}u{flags}
              int strlen = LE.getuint32(body, 0);
              String req_name = new String(body, 4, strlen);
              int flags = LE.getuint32(body, 4 + strlen + 1);
              //TODO : check flags and permission...
              path = req_name;
              msg_type = MSG_RETURN;
              sign.value = "u";
              body = new byte[4];
              LE.setuint32(body, 0, 0);  //result code
              break;
            }
            case "ReleaseName": {
              //body = s{name}
              path = genUniqueName();
              msg_type = MSG_RETURN;
              sign.value = "u";
              body = new byte[4];
              LE.setuint32(body, 0, 0);  //result code
              break;
            }
            case "AddWatch": {
              int strlen = LE.getuint32(body, 0);
              String rules = new String(body, 4, strlen);
              addWatch(rules);
              break;
            }
            case "RemoveWatch": {
              int strlen = LE.getuint32(body, 0);
              String rules = new String(body, 4, strlen);
              removeWatch(rules);
              break;
            }
            default: {
              msg_type = MSG_ERROR;
              sign.value = "s";
              body = genStringBody("Error:member not found");
              break;
            }
          }
        }
      } else {
        if (client_dest == null) {
          client_dest = getClient(dest_str);
        }
      }
      if (client_dest == null) {
        //send ERROR back to client:dest unknown
        msg_type = MSG_ERROR;
        sign.value = "s";
        body = genStringBody("Error:Dest not found");
        client_dest = this;
        reply = new Field();
        reply.type = FIELD_REPLY_SERIAL;
        reply.sign = "u";
        reply.value = msg_serial;
        fields.add(reply);
      }
      //write header
      packet.reset();
      packet.writeByte(msg_endian);
      packet.writeByte(msg_type);
      packet.writeByte(msg_flags);
      packet.writeByte(msg_ver);
      packet.writeInt(0);  //body length (patch later)
      int body_offset = packet.length - 4;
      packet.writeInt(msg_serial);
      packet.writeInt(0);  //fields length (patch later)
      int fields_offset = packet.length - 4;
      int fields_start = packet.length;
      //write fields
      for(Field field : fields) {
        field.write();
      }
      //patch fields size (excluding end of header padding to 8 bytes)
      int fields_size = packet.length - fields_start;
      if (debug) {
        JFLog.log(path + "\r\nfields_size=" + fields_size);
      }
      LE.setuint32(packet.data, fields_offset, fields_size);

      int length = 16 + fields_size;
      //add padding to 8 bytes
      int padding = (8 - (length % 8)) & 0x7;
      length += padding;
      //add body length
      length += body.length;

      int packet_length = 16 + length;
      if (packet_length > packet.data.length) {
        JFLog.log(path + "\r\nminLength:" + packet_length);
        packet.minLength(packet_length);
      }

      //append body
      walign(8);
      int body_start = packet.length;
      packet.write(body);

      //patch body size
      int body_size = packet.length - body_start;
      if (debug) {
        JFLog.log(path + "\r\nbody_size=" + body_size);
      }
      LE.setuint32(packet.data, body_offset, body_size);

      //write to client
      if (debug) {
        JFLog.log("write=" + packet.length);
      }
      synchronized (client_dest.write_lock) {
        int to_write = packet.length;
        int offset_write = 0;
        while (to_write > 0) {
          int write = client_dest.client.write(packet.wrap(offset_write, to_write));
          if (debug) {
            JFLog.log("wrote=" + write);
          }
          if (write <= 0) throw new Exception("write failed");
          offset_write += write;
          to_write -= write;
        }
      }
      //remove added fields (msg_signal() may call msg_call() repeated)
      fields.remove(sender);
      if (reply != null) {
        fields.remove(reply);
      }
    }

    private void msg_signal() throws Exception {
      Watch signal = new Watch();
      for(Field field : fields) {
        switch (field.type) {
          case FIELD_SENDER: signal.sender = (String)field.value; signal.path = signal.sender; break;
          case FIELD_DEST: signal.dest = (String)field.value; break;
          case FIELD_INTERFACE: signal.iface = (String)field.value; break;
          case FIELD_OBJECT: signal.obj = (String)field.value; break;
          case FIELD_MEMBER: signal.member = (String)field.value; break;
        }
      }
      if (signal.isEmpty()) return;
      synchronized (watches_lock) {
        for(Watch watch : watches) {
          if (watch.matches(signal)) {
            msg_call(watch.client);
          }
        }
      }
    }

    private void addWatch(String rules) {
      String[] rs = rules.split("[,]");
      Watch rule_set = new Watch();
      rule_set.client = this;
      for(String r : rs) {
        rule_set.set(r.trim());
      }
      if (rule_set.isEmpty()) return;
      synchronized (watches_lock) {
        watches.add(rule_set);
      }
    }

    private void removeWatch(String rules) {
      String[] rs = rules.split("[,]");
      Watch rule_set = new Watch();
      rule_set.client = this;
      for(String r : rs) {
        rule_set.set(r.trim());
      }
      if (rule_set.isEmpty()) return;
      synchronized (watches_lock) {
        for(Watch watch : watches) {
          if (watch.matches(rule_set)) {
            watches.remove(watch);
            return;
          }
        }
      }
    }

    private class Field {
      public byte type;
      public String sign;
      public Object value;  //variant
      public void write() throws Exception {
        walign(8);
        packet.writeByte(type);
        write_sign(sign);
        if (value instanceof String) {
          if (type == FIELD_SIGNATURE) {
            packet.writeByte((byte)value.toString().length());
          } else {
            walign(4);
            packet.writeInt(value.toString().length());
          }
          packet.writeString(value.toString());
          packet.writeByte((byte)0);
        } else if (value instanceof Integer) {
          walign(4);
          packet.writeInt((Integer)value);
        } else {
          JFLog.log("Unknown Field type:" + value.getClass());
        }
      }
      public String toString() {
        return field_names[type] + "=" + value;
      }
    }

  }

  private static class Watch {
    public Client client;
    public String sender;
    public String dest;
    public String path;
    public String iface;
    public String obj;
    public String member;

    public void set(String kv) {
      int idx = kv.indexOf("=");
      if (idx == -1) return;
      String key = kv.substring(0, idx);
      String value = kv.substring(idx + 1);
      if (value.startsWith("'") && value.endsWith("'")) {
        //remove quotes
        value = value.substring(1, value.length() - 1);
      }
      switch (key) {
        case "sender": sender = value; break;
        case "destination": dest = value; break;
        case "path": path = value; break;
        case "interface": iface = value; break;
        case "object": obj = value; break;
        case "member": member = value; break;
      }
    }

    public boolean isEmpty() {
      if (sender != null) return false;
      if (dest != null) return false;
      if (path != null) return false;
      if (iface != null) return false;
      if (obj != null) return false;
      if (member != null) return false;
      return true;
    }

    public boolean matches(Watch other) {
      if (sender != null) {
        if (other.sender == null || !sender.equals(other.sender)) return false;
      }
      if (dest != null) {
        if (other.dest == null || !dest.equals(other.dest)) return false;
      }
      if (path != null) {
        if (other.path == null || !path.equals(other.path)) return false;
      }
      if (iface != null) {
        if (other.iface == null || !iface.equals(other.iface)) return false;
      }
      if (obj != null) {
        if (other.obj == null || !obj.equals(other.obj)) return false;
      }
      if (member != null) {
        if (other.member == null || !member.equals(other.member)) return false;
      }
      return true;
    }
  }

  public static void main(String[] args) {
    serviceStart(args);
  }
}
