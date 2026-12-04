package javaforce;

import java.io.*;
import java.util.*;

/** SVG Creator.
 *
 * Useful for creating charts on websites.
 *
 * @author pquiring
 */

public class SVG {
  private ArrayList<String> shapes = new ArrayList<>();

  private String color(int rgb) {
    return String.format("#%06x", rgb);
  }

  public void addCircle(float x, float y, float radius, int fill_color) {
    StringBuilder shape = new StringBuilder();
    shape.append(String.format("<circle cx=\"%f\" cy=\"%f\" r=\"%f\" fill=\"%s\" />", x, y, radius, color(fill_color)));
    shapes.add(shape.toString());
  }

  public void addRectangle(float x, float y, float width, float height, int fill_color) {
    StringBuilder shape = new StringBuilder();
    shape.append(String.format("<rect x=\"%f\" y=\"%f\" width=\"%f\" height=\"%f\" fill=\"%s\" />", x, y, width, height, color(fill_color)));
    shapes.add(shape.toString());
  }

  public String generate(int view_x, int view_y, int view_width, int view_height, int render_width, int render_height, int fill_color) {
    StringBuilder svg = new StringBuilder();
    svg.append(
      String.format("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"%d %d %d %d\" width=\"%d\" height=\"%d\" fill=\"%s\" version=\"1.1\">\r\n",
        view_x, view_y, view_width, view_height, render_width, render_height, color(fill_color)
      )
    );
    for(String shape : shapes) {
      svg.append(shape);
      svg.append("\r\n");
    }
    svg.append("</svg>");
    svg.append("\r\n");
    return svg.toString();
  }

  public void reset() {
    shapes.clear();
  }

  public static void main(String[] args) {
    SVG svg = new SVG();
    svg.addCircle(50, 50, 10, 0xff0000);
    svg.addRectangle(100, 50, 10, 10, 0x00ff00);
    svg.addCircle(150, 50, 10, 0x0000ff);
    String str = svg.generate(0, 0, 200, 200, 200, 200, 0x000000);
    String file = "test.svg";
    try {
      FileOutputStream fos = new FileOutputStream(file);
      fos.write(str.getBytes());
      fos.close();
    } catch (Exception e) {
      JFLog.log(e);
    }
  }
}
