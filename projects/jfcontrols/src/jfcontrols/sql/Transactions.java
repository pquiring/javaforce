package jfcontrols.sql;

import java.util.*;

import javaforce.*;
import javaforce.controls.*;

import jfcontrols.db.*;
import jfcontrols.tags.*;

/** Transactions service.
 *
 * Inserts data (PLC tags) into SQL databases on a timer.
 *
 * @author pquiring
 */

public class Transactions {
  private static Transactions service;

  private Object lock = new Object();
  private ArrayList<Worker> workers = new ArrayList<>();

  public static void start() {
    service = new Transactions();
    service.init();
  }

  private void init() {
    TransactionRow[] rows = Database.getTransactions();
    synchronized (lock) {
      for(TransactionRow row : rows) {
        Worker worker = new Worker(row);
        workers.add(worker);
        worker.start();
      }
    }
  }

  public void stop() {
    synchronized (lock) {
      for(Worker worker : workers) {
        worker.cancel();
      }
      workers.clear();
    }
  }

  public void add(TransactionRow t) {
    synchronized (lock) {
      Worker worker = new Worker(t);
      workers.add(worker);
      worker.start();
    }
  }

  public void remove(TransactionRow t) {
    synchronized (lock) {
      for(Worker worker : workers) {
        if (worker.t == t) {
          worker.cancel();
          workers.remove(worker);
          return;
        }
      }
    }
  }

  private static class Worker extends Thread {
    public TransactionRow t;

    private boolean active;
    private SQL sql;

    public Worker(TransactionRow t) {
      this.t = t;
    }

    public void run() {
      active = true;

      while (active) {
        int secs = t.getIntervalSeconds();
        for(int a=0;a<secs;a++) {
          if (!active) return;
          JF.sleep(1000);
        }
        if (!active) break;
        StringBuilder cols = new StringBuilder();
        StringBuilder vals = new StringBuilder();
        boolean first = true;
        for(SQLColumn col : t.cols) {
          if (!first) cols.append(",");
          cols.append(col.name);
          if (col.type == SQLColumn.TYPE_PLC) {
            RemoteController ctrl = RemoteControllers.getController(col.cid);
            TagBase tag = ctrl.getTag(col.tag);
            if (!first) vals.append(",");
            if (tag == null) {
              vals.append("null");
            } else {
              boolean quoted = tag.type == TagType.string;
              if (quoted) vals.append("'");
              vals.append(tag.getValue());
              if (quoted) vals.append("'");
            }
          } else {
            if (!first) vals.append(",");
            vals.append(col.tag);
          }
          first = false;
        }
        String query = String.format("insert (%s) into %s values (%s)", cols.toString(), t.table, vals.toString());
        sql = Database.createSQL(t.sql);
        if (!sql.execute(query)) {
          JFLog.log(sql.lastException);
        }
        sql.close();
      }
    }

    public void cancel() {
      active = false;
    }
  }
}
