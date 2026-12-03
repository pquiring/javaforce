package javaforce.controls.opcua;

import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

import javaforce.*;
import javaforce.controls.*;
import javaforce.net.*;

/** OPC UA Server.
 *
 * TODO : Validate username/password.
 *
 * @author pquiring
 */

public class OPCUAServer extends OPCUA {

  private HashMap<String, PLC> plcs = new HashMap<>();
  private HashMap<String, TagGroup> groups = new HashMap<>();
  private ServerSocket ss;
  private Server server;
  private boolean active;
  private byte[] server_cert;

  public static boolean debug = false;
  public static boolean validate = true;

  /** Register a PLC. */
  public void registerPLC(String name, PLC plc) {
    plcs.put(name, plc);
  }

  /** Register a PLC with a TagGroup.
   *
   * If the TagGroup is activly reading tags it can serve as a Tag value cache.
   */
  public void registerPLC(String name, PLC plc, TagGroup group) {
    plcs.put(name, plc);
    groups.put(name, group);
  }

  /** Unregister a PLC. */
  public void unregisterPLC(String name) {
    plcs.remove(name);
  }

  public boolean hasPLC(String name) {
    return plcs.containsKey(name);
  }

  /** Start Server on default port (4840). */
  public boolean start() {
    return start(PORT_DEFAULT);
  }

  /** Start Server on custom port. */
  public boolean start(int port) {
    if (ss != null) return false;
    try {
      JFLog.log("OPCUAServer starting on port " + port);
      load_cert();
      ss = new ServerSocket(port);
      active = true;
      server = new Server();
      server.start();
      return true;
    } catch (Exception e) {
      JFLog.log(e);
      return false;
    }
  }

  /** Stop Server. */
  public boolean stop() {
    if (!active) return false;
    JFLog.log("OPCUAServer stopping...");
    active = false;
    if (ss != null) {
      try { ss.close(); } catch (Exception e) {}
      ss = null;
    }
    return true;
  }

  /** Returns true if Server is active. */
  public boolean isActive() {
    return active;
  }

  /** Load server certificate for password encryption. */
  private void load_cert() {
    try {
      server_cert = KeyMgmt.getDefaultServer().getCRT("server").getEncoded();
    } catch (Exception e) {
      JFLog.log(e);
    }
  }

  private Object clients_lock = new Object();
  private ArrayList<Client> clients = new ArrayList<>();

  private class Server extends Thread {
    private ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();
    public void run() {
      while (active) {
        try {
          Socket s = ss.accept();
          Client client = new Client(s);
          threads.submit(client);
        } catch (Exception e) {
          JFLog.log(e);
        }
      }
    }
  }

  private Object channel_id_lock = new Object();
  private int next_channel_id = 0x10;

  private int get_next_channel_id() {
    synchronized (channel_id_lock) {
      return next_channel_id++;
    }
  }

  private Object token_id_lock = new Object();
  private int next_token_id = 0x100;

  private int get_next_token_id() {
    synchronized (token_id_lock) {
      return next_token_id++;
    }
  }

  private class Client implements Runnable {
    private Socket s;
    private InputStream is;
    private OutputStream os;
    private boolean client_active;
    private Packet packet;
    private int channel_id;
    private int token_id;
    private int seq_num;
    private int req_id;
    private byte[] server_nonce;
    private GUID session_id;
    private byte[] auth_id;

    public Client(Socket s) {
      this.s = s;
    }

    public void run() {
      synchronized (clients_lock) {
        clients.add(this);
      }
      client_active = true;
      try {
        is = s.getInputStream();
        os = s.getOutputStream();
        while (client_active && s.isConnected()) {
          //read packet
          packet = read_packet(is);
          //decode packet
          String msg_type = get_packet_msg_type(packet);
          if (debug) JFLog.log("msg_type=" + msg_type);
          switch (msg_type) {
            case MSG_TYPE_HEL: hello_response(); break;
            case MSG_TYPE_OPN: open_secure_channel_response(); break;
            case MSG_TYPE_MSG: message_response(); break;
            default: throw new Exception("Unknown msg_type:" + msg_type);
          }
        }
      } catch (Exception e) {
        JFLog.log(e);
      }
      disconnect();
      synchronized (clients_lock) {
        clients.remove(this);
      }
    }

    public void disconnect() {
      client_active = false;
      if (s != null) {
        try { s.close(); } catch (Exception e) {}
        s = null;
      }
    }

    private void generate_nonce() {
      Random r = new Random();
      server_nonce = new byte[32];
      r.nextBytes(server_nonce);
    }

    private void generate_session_id() {
      session_id = GUID.generate();
    }

    private void generate_auth_id() {
      Random r = new Random();
      auth_id = new byte[32];
      r.nextBytes(auth_id);
    }

    private void hello_response() throws Exception {
      Packet reply = new Packet(Endian.L);
      write_header(reply, MSG_TYPE_ACK);
      reply.writeInt(0);  //version
      reply.writeInt(64 * 1024 - 1);  //recv buffer size
      reply.writeInt(64 * 1024 - 1);  //send buffer size
      reply.writeInt(2 * 1024 * 1024);  //max msg size
      reply.writeInt(64);  //max chunk count
      patch_header_length(reply);
      os.write(reply.toByteArray());
    }

    private void open_secure_channel_response() throws Exception {
      channel_id = packet.readInt();  //ignored
      String sec_policy_uri = read_string(packet);
      byte[] sender_cert = read_blob(packet);
      byte[] recvr_cert_thumbprint = read_blob(packet);
      int seq_num = packet.readInt();
      int req_id = packet.readInt();
      //Message {
        short request = (short)read_node_id(packet);
        if (request != OPEN_SECURE_CHANNEL_REQ) throw new Exception("OPCUAServer.open_secure_channel_response:invalid request");
        //RequestHeader {
          Object auth_token = read_node_id(packet);
          long ts = toUnix(packet.readLong());
          int req_handle = packet.readInt();
          int diag = packet.readInt();
          String audit_entry_id = read_string(packet);
          int timeout = packet.readInt();
          //ExtensionObject {
            read_node_id(packet);
            byte mask = packet.readByte();
          //}
        //}
        int client_version = packet.readInt();  //0
        int sec_token_req_type = packet.readInt();  //0 = issue
        int msg_sec_mode = packet.readInt();  //1
        byte[] client_nonce = read_blob(packet);  //null
        int req_lifetime = packet.readInt();
      //}
      if (validate && packet.available() != 0) throw new Exception("Packet validation failed");
      Packet reply = new Packet(Endian.L);
      write_header(reply, MSG_TYPE_OPN);
      channel_id = get_next_channel_id();
      token_id = get_next_token_id();
      reply.writeInt(channel_id);  //channel id
      write_string(reply, SECURITY_POLICY_NONE);  //policy uri
      reply.writeInt(-1);  //sender cert
      reply.writeInt(-1);  //recv cert thumbprint
      reply.writeInt(seq_num);  //seq num
      reply.writeInt(req_id);  //req id
      //type_id {
        write_node_id(reply, NODE_ID_SHORT, INDEX_0, OPEN_SECURE_CHANNEL_RES);
      //}
      //OpenSecureChannelResponse {
        //ResponseHeader {
          reply.writeLong(toOPC(System.currentTimeMillis()));  //timestamp
          reply.writeInt(req_id);  //req handle
          reply.writeInt(0);  //service result
          reply.writeByte((byte)0);  //diag
          reply.writeInt(-1);  //string table
          //ExtensionObject {
            //type_id {
              write_node_id(reply, NODE_ID_BYTE, (byte)0);
            //}
            reply.writeByte((byte)0x00);  //encoding mask bits
          //}
        //}
        reply.writeInt(0);  //service protocol version (0)
        //SecurityToken {
          reply.writeInt(channel_id);  //channel id
          reply.writeInt(token_id);  //token id
          reply.writeLong(toOPC(System.currentTimeMillis()));  //created at
          reply.writeInt(0x36ee80);  //revised lifetime (3600000)
        //}
        reply.writeInt(-1);  //server nonce
      //}
      patch_header_length(reply);
      os.write(reply.toByteArray());
    }

    private void message_response() throws Exception {
      int msg_channel_id = packet.readInt();  //channel id
      int msg_token_id = packet.readInt();  //token id
      seq_num = packet.readInt();
      req_id = packet.readInt();
      //Message {
        short request = (short)read_node_id(packet);
        switch (request) {
          case GET_ENDPOINTS_REQ:
            get_endpoints_response();
            break;
          case CREATE_SESSION_REQ:
            create_session_response();
            break;
          case ACTIVATE_SESSION_REQ:
            activate_session_response();
            break;
          case CLOSE_SESSION_REQ:
            close_session_response();
            break;
          case BROWSE_TAG_REQ:
            browse_response();
            break;
          case READ_TAG_REQ:
            read_tag_response();
            break;
          case WRITE_TAG_REQ:
            write_tag_response();
            break;
          default:
            throw new Exception("OPCUAServer:Unknown Request:0x" + Integer.toHexString(request));
        }
      //}
    }

    private void get_endpoints_response() throws Exception {
      //header and node_id already read
      //GetEndpointsRequest {
        //RequestHeader {
          Object auth_token = read_node_id(packet);
          long ts = toUnix(packet.readLong());
          int req_handle = packet.readInt();
          int diag = packet.readInt();
          String audit_entry_id = read_string(packet);
          int timeout = packet.readInt();
          //ExtensionObject {
            read_node_id(packet);
            byte mask = packet.readByte();
          //}
        //}
      //}
      if (validate && packet.available() != 0) throw new Exception("Packet validation failed");
      Packet reply = new Packet(Endian.L);
      write_header(reply, MSG_TYPE_MSG);
      reply.writeInt(channel_id);  //channel id
      reply.writeInt(token_id);  //token id
      reply.writeInt(seq_num);  //seq num
      reply.writeInt(req_id);  //req id
      //type_id {
        write_node_id(reply, NODE_ID_SHORT, INDEX_0, CLOSE_SESSION_RES);
      //}
      //CloseSessionResponse {
      //}
      patch_header_length(reply);
    }

    private void create_session_response() throws Exception {
      //header and node_id already read
      //CreateSessionRequest {
        //RequestHeader {
          Object auth_token = read_node_id(packet);
          long ts = toUnix(packet.readLong());
          int req_handle = packet.readInt();
          int diag = packet.readInt();
          String audit_entry_id = read_string(packet);
          int timeout = packet.readInt();
          //ExtensionObject {
            read_node_id(packet);
            byte mask = packet.readByte();
          //}
        //}
        //ClientDescription {
          String app_uri = read_string(packet);
          String prod_uri = read_string(packet);
          String app_name = read_text(packet);
          int app_type = packet.readInt();
          String gateway_server_uri = read_string(packet);
          String discovery_profile_uri = read_string(packet);
          int discovery_url_count = packet.readInt();
          for(int a=0;a<discovery_url_count;a++) {
            read_string(packet);
          }
        //
        String server_uri = read_string(packet);
        String endpoint_url = read_string(packet);
        String session_name = read_string(packet);
        byte[] client_nonce = read_blob(packet);
        byte[] client_cert = read_blob(packet);
        long session_timeout = packet.readLong();
        int max_msg_size = packet.readInt();
      //}
      if (validate && packet.available() != 0) throw new Exception("Packet validation failed");
      generate_nonce();
      generate_session_id();
      generate_auth_id();
      Packet reply = new Packet(Endian.L);
      write_header(reply, MSG_TYPE_MSG);
      reply.writeInt(channel_id);  //channel id
      reply.writeInt(token_id);  //token id
      reply.writeInt(seq_num);  //seq num
      reply.writeInt(req_id);  //req id
      //type_id {
        write_node_id(reply, NODE_ID_SHORT, INDEX_0, CREATE_SESSION_RES);
      //}
      //CreateSessionResponse {
        //ResponseHeader {
          reply.writeLong(toOPC(System.currentTimeMillis()));  //timestamp
          reply.writeInt(req_handle);  //req handle
          reply.writeInt(0);  //service result (0=success)
          reply.writeByte((byte)0);  //service diag
          reply.writeInt(-1);  //StringTable : length = -1 (null)
          //ExtensionObject {
            //type_id {
              write_node_id(reply, NODE_ID_BYTE, (byte)0);
            //}
            reply.writeByte((byte)0);  //encoding mask
          //}
          //type_id {
            write_node_id(reply, NODE_ID_STRING, "Session:" + session_id.toString(false, false));
          //}
          //type_id {
            write_node_id(reply, NODE_ID_OPAQUE, auth_id);
          //}
        //}
        reply.writeLong(120000);  //session timeout
        write_blob(reply, server_nonce);
        write_blob(reply, server_cert);
        //ServerEndPoints {
          int numendpoints = 1;
          reply.writeInt(numendpoints);
          for(int a=0;a<numendpoints;a++) {
            write_string(reply, "server-url");
            write_string(reply, "app-url");
            write_string(reply, null);  //product
            //AppName {
              reply.writeByte((byte)0);  //encoding (0)
              reply.writeInt(0);  //apptype (0=server)
              write_string(reply, null);  //gateway uri
              write_string(reply, null);  //discovery uri
            //}
            reply.writeInt(-1);  //discovery urls array (-1=none)
            write_blob(reply, null);  //server cert
            reply.writeInt(0);  //msg security mode (0=none)
            write_string(reply, SECURITY_POLICY_NONE);  //endpoint security policy
            //UserIdentityTokens {
              reply.writeInt(1);  //user identity tokens
              for(int b=0;b<1;b++) {
                write_string(reply, "username");  //policy id
                reply.writeInt(1);  //user token type (1=username)
                write_string(reply, null);  //issued token type
                write_string(reply, null);  //endpoint url
                write_string(reply, SECURITY_POLICY_BASIC256);  //endpoint security policy
              }
            //}
            write_string(reply, TRANSPORT_PROFILE);  //transpport profile uri
            reply.writeByte((byte)32);  //sec level (varies)
          }
        //}
        reply.writeInt(0);  //server software certs (0)
        //ServerSignData {
          write_string(reply, null);  //algo
          write_blob(reply, null);  //sign
        //}
        reply.writeInt(0x200000);  //max msg size
      //}

      patch_header_length(reply);
      os.write(reply.toByteArray());
    }

    private void activate_session_response() throws Exception {
      //header and node_id already read
      //ActivateSessionRequest {
        //RequestHeader {
          Object auth_token = read_node_id(packet);
          long ts = toUnix(packet.readLong());
          int req_handle = packet.readInt();
          int diag = packet.readInt();
          String audit_entry_id = read_string(packet);
          int timeout = packet.readInt();
          //ExtensionObject {
            read_node_id(packet);
            byte mask = packet.readByte();
          //}
        //}
        //ClientSignature {
          read_string(packet);
          read_blob(packet);
        //}
        //ClientSoftwareCert {
          packet.readInt();  //array of SignedSoftwareCertificate
        //}
        //LocaleIDs {
          packet.readInt();  //array of String
        //}
        //UserIdentityToken {
          short token_type = (short)read_node_id(packet);
          if (token_type != USER_TOKEN) {
            throw new Exception("Unknown UserIdentityToken:0x" + Integer.toHexString(token_type));
          }
          byte encoding_bits = packet.readByte();
          //UserNameIdentityToken {
            int token_length = packet.readInt();  //struct length (ignored)
            String type = read_string(packet);  //"username"
            String username = read_string(packet);  //username
            byte[] pass = read_blob(packet);  //encoded password
            String pass_encoding = read_string(packet);  //encryption algo
          //}
        //}
        //UserTokenSignature {
          read_string(packet);
          read_blob(packet);
        //}
      //}
      if (validate && packet.available() != 0) throw new Exception("Packet validation failed");
      Packet reply = new Packet(Endian.L);
      write_header(reply, MSG_TYPE_MSG);
      reply.writeInt(channel_id);  //channel id
      reply.writeInt(token_id);  //token id
      reply.writeInt(seq_num);  //seq num
      reply.writeInt(req_id);  //req id
      //type_id {
        write_node_id(reply, NODE_ID_SHORT, INDEX_0, ACTIVATE_SESSION_RES);
      //}
      //ActivateSessionResponse {
        //ResponseHeader {
          reply.writeLong(toOPC(System.currentTimeMillis()));  //timestamp
          reply.writeInt(req_handle);  //req handle
          reply.writeInt(0);  //service result (0=success)
          reply.writeByte((byte)0);  //service diag
          reply.writeInt(-1);  //StringTable : length = -1 (null)
          //ExtensionObject {
            //type_id {
              write_node_id(reply, NODE_ID_BYTE, (byte)0);
            //}
            reply.writeByte((byte)0);  //encoding mask
          //}
        //}
        write_blob(reply, server_nonce);  //server nonce
        reply.writeInt(0);  //Array of Status code
        reply.writeInt(0);  //diag info
      //}
      patch_header_length(reply);
      os.write(reply.toByteArray());
    }

    private void close_session_response() throws Exception {
      //header and node_id already read
      //CloseSessionRequest {
        //RequestHeader {
          Object auth_token = read_node_id(packet);
          long ts = toUnix(packet.readLong());
          int req_handle = packet.readInt();
          int diag = packet.readInt();
          String audit_entry_id = read_string(packet);
          int timeout = packet.readInt();
          //ExtensionObject {
            read_node_id(packet);
            byte mask = packet.readByte();
          //}
        //}
        packet.readByte();  //delete subscriptions
      //}
      if (validate && packet.available() != 0) throw new Exception("Packet validation failed");
      Packet reply = new Packet(Endian.L);
      write_header(reply, MSG_TYPE_MSG);
      reply.writeInt(channel_id);  //channel id
      reply.writeInt(token_id);  //token id
      reply.writeInt(seq_num);  //seq num
      reply.writeInt(req_id);  //req id
      //type_id {
        write_node_id(reply, NODE_ID_SHORT, INDEX_0, CLOSE_SESSION_RES);
      //}
      //CloseSessionResponse {
        //ResponseHeader {
          reply.writeLong(toOPC(System.currentTimeMillis()));  //timestamp
          reply.writeInt(req_handle);  //req handle
          reply.writeInt(0);  //service result (0=success)
          reply.writeByte((byte)0);  //service diag
          reply.writeInt(-1);  //StringTable : length = -1 (null)
          //ExtensionObject {
            //type_id {
              write_node_id(reply, NODE_ID_BYTE, (byte)0);
            //}
            reply.writeByte((byte)0);  //encoding mask
          //}
        //}
      //}
      patch_header_length(reply);
      os.write(reply.toByteArray());
    }

    private void browse_response() throws Exception {
      //header and node_id already read
      //BrowseRequest {
        //RequestHeader {
          Object auth_token = read_node_id(packet);
          long ts = toUnix(packet.readLong());
          int req_handle = packet.readInt();
          int diag = packet.readInt();
          String audit_entry_id = read_string(packet);
          int timeout = packet.readInt();
          //ExtensionObject {
            read_node_id(packet);
            byte mask = packet.readByte();
          //}
        //}
        int count = packet.readInt();  //NodesToBrowse
        for(int a=0;a<count;a++) {
          read_node_id(packet);  //node id
          int node_dir = packet.readInt();  //browse dir
          read_node_id(packet);  //ref type id
          packet.readByte();  //include subtypes (1=yes)
          int node_mask = packet.readInt();  //node class mask (0=all)
          int node_result_mask = packet.readInt();  //result mask (0x3f)
        }
      //}
      if (validate && packet.available() != 0) throw new Exception("Packet validation failed");
      Packet reply = new Packet(Endian.L);
      write_header(reply, MSG_TYPE_MSG);
      reply.writeInt(channel_id);  //channel id
      reply.writeInt(token_id);  //token id
      reply.writeInt(seq_num);  //seq num
      reply.writeInt(req_id);  //req id
      //type_id {
        write_node_id(reply, NODE_ID_SHORT, INDEX_0, BROWSE_TAG_RES);
      //}
      //BrowseResponse {
        //ResponseHeader {
          reply.writeLong(toOPC(System.currentTimeMillis()));  //timestamp
          reply.writeInt(req_handle);  //req handle
          reply.writeInt(0);  //service result (0=success)
          reply.writeByte((byte)0);  //service diag
          reply.writeInt(-1);  //StringTable : length = -1 (null)
          //ExtensionObject {
            //type_id {
              write_node_id(reply, NODE_ID_BYTE, (byte)0);
            //}
            reply.writeByte((byte)0);  //encoding mask
          //}
        //}
        count = 2;
        reply.writeInt(count);
        {  //index 0
          write_node_id(reply, NODE_ID_BYTE, 35);
          reply.writeByte((byte)1);  //isForward? (1=true)
          write_node_id(reply, NODE_ID_SHORT, 2253);
          //QualifiedName {
            reply.writeShort(INDEX_0);  //index
            write_string(reply, "Server");
          //}
          //LocalizedText {
            write_text(reply, "en", "Server");
          //}
          reply.writeInt(1);  //node class (1=object)
          write_node_id(reply, NODE_ID_SHORT, 2004);  //type definition
        }
        {  //index 1
          write_node_id(reply, NODE_ID_BYTE, 47);
          reply.writeByte((byte)1);  //isForward? (1=true)
          write_node_id(reply, NODE_ID_STRING, INDEX_1, "Devices");
          //QualifiedName {
            reply.writeShort(INDEX_1);  //index
            write_string(reply, "Devices");
          //}
          //LocalizedText {
            write_text(reply, "en", "Devices");
          //}
          reply.writeInt(1);  //node class (1=object)
          write_node_id(reply, NODE_ID_BYTE, 61);  //type definition
        }
      //}
      patch_header_length(reply);
      os.write(reply.toByteArray());
    }

    private void read_tag_response() throws Exception {
      //header and node_id already read
      //ReadRequest {
        //RequestHeader {
          Object auth_token = read_node_id(packet);
          long ts = toUnix(packet.readLong());
          int req_handle = packet.readInt();
          int diag = packet.readInt();
          String audit_entry_id = read_string(packet);
          int timeout = packet.readInt();
          //ExtensionObject {
            read_node_id(packet);
            byte mask = packet.readByte();
          //}
        //}
        packet.readLong();  //max age
        int ts_bits = packet.readInt();  //timestamps (0x02 = both)
        int count = packet.readInt();
        String[] tags = new String[count];
        for(int a=0;a<count;a++) {
          Object obj = read_node_id(packet);
          if (obj instanceof Short) {
            tags[a] = "@" + (short)obj;
          }
          else if (obj instanceof String) {
            tags[a] = (String)obj;
          }
          else {
            throw new Exception("OPCUAServer.read:Unknown tag type");
          }
          int attr_id = packet.readInt();
          String idx_range = read_string(packet);
          //QualifiedName {
            short id = packet.readShort();
            String name = read_string(packet);
          //}
        }
      //}
      if (validate && packet.available() != 0) throw new Exception("Packet validation failed");
      Packet reply = new Packet(Endian.L);
      write_header(reply, MSG_TYPE_MSG);
      reply.writeInt(channel_id);  //channel id
      reply.writeInt(token_id);  //token id
      reply.writeInt(seq_num);  //seq num
      reply.writeInt(req_id);  //req id
      //type_id {
        write_node_id(reply, NODE_ID_SHORT, INDEX_0, READ_TAG_RES);
      //}
      //ReadResponse {
        //ResponseHeader {
          reply.writeLong(toOPC(System.currentTimeMillis()));  //timestamp
          reply.writeInt(req_handle);  //req handle
          reply.writeInt(0);  //service result (0=success)
          reply.writeByte((byte)0);  //service diag
          reply.writeInt(-1);  //StringTable : length = -1 (null)
          //ExtensionObject {
            //type_id {
              write_node_id(reply, NODE_ID_BYTE, (byte)0);
            //}
            reply.writeByte((byte)0);  //encoding mask
          //}
        //}
        long opc_now = toOPC(System.currentTimeMillis());
        reply.writeInt(count);
        for(int a=0;a<count;a++) {
          String tag = tags[a];
          byte tag_mask = (byte)0x08;  //0x08 = has server ts, 0x04 = has source ts, 0x02 = has status code, 0x01 = has value
          if (ts_bits == 0x02) {
            tag_mask |= 0x04;
          }
          byte tag_type = (byte)0;  //TYPE_...
          byte[] value = null;
          if (tag.startsWith("@")) {
            //build in tags
            int tag_id = Integer.valueOf(tag.substring(1));
            switch (tag_id) {
              case MAX_READ_TAGS:
                tag_type = TYPE_UINT32;
                value = new byte[] {16,0,0,0};
                break;
              case MAX_WRITE_TAGS:
                tag_type = TYPE_UINT32;
                value = new byte[] {16,0,0,0};
                break;
              default:
                throw new Exception("Unknown tag:" + tag);
            }
          } else {
            //[plc]tag
            if (!tag.startsWith("[")) throw new Exception("bad tag format");
            tag = tag.substring(1);
            int idx = tag.indexOf("]");
            if (idx == -1) throw new Exception("bad tag format");
            String plc_name = tag.substring(0, idx);
            tag = tag.substring(idx + 1);
            PLC plc = plcs.get(plc_name);
            if (plc != null) {
              TagGroup group = groups.get(plc_name);
              if (group != null && group.isActive() && group.hasTag(tag)) {
                value = group.getTag(tag).getValue();
              } else {
                if (plc.connect()) {
                  value = plc.readTag(tag);
                  plc.disconnect();
                }
              }
              if (value != null) {
                switch (value.length) {
                  case 1: tag_type = TYPE_UINT8; break;
                  case 2: tag_type = TYPE_UINT16; break;
                  case 4: tag_type = TYPE_UINT32; break;
                  case 8: tag_type = TYPE_UINT64; break;
                }
              } else {
                JFLog.log("PLC.readTag() failed");
              }
            } else {
              JFLog.log("PLC not fouud:" + plc_name);
            }
          }
          if (value != null) {
            tag_mask |= 0x01;  //has value
          }
          reply.writeByte(tag_mask);
          if (value != null) {
            reply.writeByte(tag_type);
            reply.write(value);
          }
          reply.writeLong(opc_now);  //source ts
          if (ts_bits == 0x02) {
            reply.writeLong(opc_now);  //server ts
          }
        }
        reply.writeInt(0);  //diag infos
      //}
      patch_header_length(reply);
      os.write(reply.toByteArray());
    }

    private void write_tag_response() throws Exception {
      //header and node_id already read
      //WriteRequest {
        //RequestHeader {
          Object auth_token = read_node_id(packet);
          long ts = toUnix(packet.readLong());
          int req_handle = packet.readInt();
          int diag = packet.readInt();
          String audit_entry_id = read_string(packet);
          int timeout = packet.readInt();
          //ExtensionObject {
            read_node_id(packet);
            byte mask = packet.readByte();
          //}
        //}
        int count = packet.readInt();
        String[] tags = new String[count];
        boolean[] results = new boolean[count];
        for(int a=0;a<count;a++) {
          Object obj = read_node_id(packet);
          if (obj instanceof String) {
            tags[a] = (String)obj;
          }
          else {
            throw new Exception("OPCUAServer.read:Unknown tag type");
          }
          int attr_id = packet.readInt();
          String idx_range = read_string(packet);
          //Value {
            byte value_encoding = packet.readByte();
            if ((value_encoding & 0x01) == 0x01) {
              //has value
              int type = packet.readByte();
              byte[] value = null;
              switch (type) {
                case TYPE_BOOLEAN:
                case TYPE_INT8:
                case TYPE_UINT8:
                  value = new byte[1];
                  break;
                case TYPE_INT16:
                case TYPE_UINT16:
                  value = new byte[2];
                  break;
                case TYPE_INT32:
                case TYPE_UINT32:
                case TYPE_FLOAT32:
                  value = new byte[4];
                  break;
                case TYPE_INT64:
                case TYPE_UINT64:
                case TYPE_FLOAT64:
                  value = new byte[8];
                  break;
                default:
                  throw new Exception("OPCUAServer:write_tag_response:unknown tag type:0x" + Integer.toHexString(type));
              }
              if (value != null) {
                packet.read(value);
              }
              String tag = tags[a];
              //[plc]tag
              if (!tag.startsWith("[")) throw new Exception("OPCUAServer:bad tag format");
              tag = tag.substring(1);
              int idx = tag.indexOf("]");
              if (idx == -1) throw new Exception("OPCUAServer:bad tag format");
              String plc_name = tag.substring(0, idx);
              tag = tag.substring(idx + 1);
              PLC plc = plcs.get(plc_name);
              if (plc != null && value != null) {
                if (plc.connect()) {
                  results[a] = plc.writeTag(tag, value);
                  plc.disconnect();
                }
              }
            }
          //}
        }
      //}
      if (validate && packet.available() != 0) throw new Exception("Packet validation failed");
      Packet reply = new Packet(Endian.L);
      write_header(reply, MSG_TYPE_MSG);
      reply.writeInt(channel_id);  //channel id
      reply.writeInt(token_id);  //token id
      reply.writeInt(seq_num);  //seq num
      reply.writeInt(req_id);  //req id
      //type_id {
        write_node_id(reply, NODE_ID_SHORT, INDEX_0, WRITE_TAG_RES);
      //}
      //ReadResponse {
        //ResponseHeader {
          reply.writeLong(toOPC(System.currentTimeMillis()));  //timestamp
          reply.writeInt(req_handle);  //req handle
          reply.writeInt(0);  //service result (0=success)
          reply.writeByte((byte)0);  //service diag
          reply.writeInt(-1);  //StringTable : length = -1 (null)
          //ExtensionObject {
            //type_id {
              write_node_id(reply, NODE_ID_BYTE, (byte)0);
            //}
            reply.writeByte((byte)0);  //encoding mask
          //}
        //}
        reply.writeInt(count);  //Array of StatusCode
        for(int a=0;a<count;a++) {
          int sc = (results[a] ? SC_SUCCESS : SC_FAILED);  //status code
          reply.writeInt(sc);
        }
        reply.writeInt(0);  //diag infos
      //}
      patch_header_length(reply);
      os.write(reply.toByteArray());
    }
  }

  /** Unit test. */
  public static void main(String[] args) {
    try {
      OPCUAServer server = new OPCUAServer();
      int port = PORT_DEFAULT;
      for(String arg : args) {
        if (arg.startsWith("--port=")) {
          port = Integer.valueOf(arg.substring(7));
        }
        if (arg.startsWith("--register=")) {
          //--register=TYPE:NAME:HOST
          String[] url = arg.substring(11).split("[:]");
          String type = url[0];
          String name = url[1];
          String host = url[2];
          PLC plc = PLCFactory.create(type);
          plc.connect(host);
          server.registerPLC(name, plc);
        }
      }
      server.start(port);
      while (server.isActive()) {
        JF.sleep(1000);
      }
    } catch (Exception e) {
      JFLog.log(e);
    }
  }
}
