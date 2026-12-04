package javaforce;

import java.io.*;
import java.util.*;

/** SVG Creator.
 *
 * Useful for creating charts on websites.
 *
 * See : https://developer.mozilla.org/en-US/docs/Web/SVG/Reference/Element
 *
 * @author pquiring
 */

public class SVG {
  private ArrayList<String> styles = new ArrayList<>();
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

  public void addLine(float x1, float y1, float x2, float y2, int fill_color) {
    StringBuilder shape = new StringBuilder();
    shape.append(String.format("<line x1=\"%f\" y1=\"%f\" x2=\"%f\" y2=\"%f\" stroke=\"%s\" />", x1, y1, x2, y2, color(fill_color)));
    shapes.add(shape.toString());
  }

  public void addFontClass(String font_class, String font_style, String font_size, String font_name) {
    StringBuilder style = new StringBuilder();
    style.append(String.format(".%s { font: %s %s %s; }", font_class, font_style, font_size, font_name));
    styles.add(style.toString());
  }

  public void addText(float x, float y, String text, String font_class, int fill_color) {
    StringBuilder shape = new StringBuilder();
    shape.append(String.format("<text x=\"%f\" y=\"%f\" class=\"%s\" fill=\"%s\">%s</text>", x, y, font_class, color(fill_color), text));
    shapes.add(shape.toString());
  }

  public String generate(int view_x, int view_y, int view_width, int view_height, int render_width, int render_height, int fill_color) {
    StringBuilder svg = new StringBuilder();
    svg.append(
      String.format("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"%d %d %d %d\" width=\"%d\" height=\"%d\" fill=\"%s\" version=\"1.1\">\r\n",
        view_x, view_y, view_width, view_height, render_width, render_height, color(fill_color)
      )
    );
    if (styles.size() > 0) {
      svg.append("<style>\r\n");
      for(String style : styles) {
        svg.append(style);
        svg.append("\r\n");
      }
      svg.append("</style>\r\n");
    }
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
    svg.addLine(0, 175, 200, 175, 0x000000);
    svg.addFontClass("small", "bold", "16px", "sans-serif");
    svg.addText(50, 25, "Sample Text", "small", 0xffff00);
    String str = svg.generate(0, 0, 200, 200, 200, 200, 0x000000);
    String file = "test.svg";
    try {
      FileOutputStream fos = new FileOutputStream(file);
      fos.write(str.getBytes());
      fos.close();
      JFLog.log("Generated test.svg");
    } catch (Exception e) {
      JFLog.log(e);
    }
  }
}
