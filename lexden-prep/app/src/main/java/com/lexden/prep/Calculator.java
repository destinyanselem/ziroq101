package com.lexden.prep;

import android.app.AlertDialog;
import android.view.Gravity;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.math.BigDecimal;
import java.math.MathContext;

/**
 * The basic on-screen calculator offered during a test: digits, the four operations, percent,
 * clear and delete, like the simple calculator in the exam software.
 */
final class Calculator {
    private static final String[] KEYS = {
            "C", "⌫", "%", "÷",
            "7", "8", "9", "×",
            "4", "5", "6", "−",
            "1", "2", "3", "+",
            "0", ".", "="
    };
    private static final String OPERATORS = "÷×−+";

    private String expr = "";
    private String result = "";
    /** True just after "=": a digit then starts a new sum, an operator carries on from the result. */
    private boolean done;

    void show(Ui ui) {
        LinearLayout box = ui.column();
        box.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(4));
        TextView exprView = ui.text("", 18, ui.muted);
        exprView.setGravity(Gravity.END);
        exprView.setSingleLine(true);
        TextView resultView = ui.bold("", 30, ui.fg);
        resultView.setGravity(Gravity.END);
        resultView.setSingleLine(true);
        LinearLayout screen = ui.column();
        screen.setBackground(ui.outlined(ui.bg, ui.line, 12));
        screen.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
        screen.addView(exprView);
        screen.addView(resultView);
        box.addView(screen);

        GridLayout grid = new GridLayout(ui.c);
        grid.setColumnCount(4);
        Runnable update = () -> {
            exprView.setText(expr.isEmpty() ? " " : expr);
            resultView.setText(result.isEmpty() ? "0" : result);
            resultView.setContentDescription("Result " + (result.isEmpty() ? "0" : result));
        };
        for (String k : KEYS) {
            boolean op = "÷×−+=%".contains(k);
            int bg = k.equals("=") ? Ui.BRAND : (op ? ui.chosen : ui.card);
            int fg = k.equals("=") || (op && ui.dark) ? Ui.WHITE : (op ? Ui.BRAND : ui.fg);
            TextView b = ui.button(k, bg, fg, v -> {
                press(k);
                update.run();
            });
            if (!k.equals("=")) b.setBackground(ui.ripple(ui.outlined(bg, ui.line, 12)));
            b.setTextSize(20);
            b.setContentDescription(describe(k));
            int span = k.equals("0") ? 2 : 1; // a wide 0 key, as on a desk calculator
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, span, span));
            lp.width = 0;
            lp.height = ui.dp(52);
            lp.setMargins(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(3));
            grid.addView(b, lp);
        }
        box.addView(grid, ui.full(10));
        update.run();
        AlertDialog d = ui.dialog().setTitle("Calculator").setView(box).setPositiveButton("Close", null).create();
        d.show();
    }

    void press(String k) {
        boolean wasDone = done;
        done = false;
        switch (k) {
            case "C":
                expr = "";
                result = "";
                break;
            case "⌫":
                if (!expr.isEmpty()) expr = expr.substring(0, expr.length() - 1);
                break;
            case "=":
                if (expr.isEmpty()) break;
                result = evaluate(expr);
                if (!result.equals("Error")) {
                    expr = result.replace('-', '−');
                    done = true;
                }
                break;
            default:
                boolean isOp = OPERATORS.contains(k);
                if (wasDone && !isOp && !k.equals("%")) {
                    expr = ""; // a new sum after "="
                    result = "";
                }
                char last = expr.isEmpty() ? ' ' : expr.charAt(expr.length() - 1);
                if (isOp && OPERATORS.indexOf(last) >= 0) {
                    expr = expr.substring(0, expr.length() - 1); // change the operator just typed
                } else if (isOp && expr.isEmpty() && !k.equals("−")) {
                    break; // a sum cannot start with ×, ÷ or +
                }
                if (expr.length() < 60) expr += k;
        }
    }

    /** What the calculator shows on its two lines, for tests. */
    String screen() {
        return expr + " | " + result;
    }

    private static String describe(String k) {
        switch (k) {
            case "C": return "Clear";
            case "⌫": return "Delete";
            case "÷": return "Divide";
            case "×": return "Multiply";
            case "−": return "Minus";
            case "+": return "Plus";
            case "=": return "Equals";
            case ".": return "Point";
            case "%": return "Percent";
            default: return k;
        }
    }

    /** Evaluates the expression with the usual order of operations; returns "Error" if it cannot. */
    static String evaluate(String s) {
        try {
            Parser p = new Parser(s);
            double v = p.expression();
            if (p.pos != s.length() || Double.isNaN(v) || Double.isInfinite(v)) return "Error";
            BigDecimal b = new BigDecimal(v).round(new MathContext(10));
            String out = b.stripTrailingZeros().toPlainString();
            if (out.length() > 16) out = b.stripTrailingZeros().toString();
            return out.equals("-0") ? "0" : out;
        } catch (IllegalArgumentException e) {
            return "Error";
        }
    }

    /**
     * Recursive-descent parser: expression = term {(+|−) term}, term = factor {(×|÷) factor},
     * factor = [−] number {%}. "50%" is 0.5, so 200 × 15% = 30.
     */
    private static final class Parser {
        final String s;
        int pos;

        Parser(String s) {
            this.s = s;
        }

        double expression() {
            double v = term();
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == '+') {
                    pos++;
                    v += term();
                } else if (c == '−' || c == '-') {
                    pos++;
                    v -= term();
                } else {
                    break;
                }
            }
            return v;
        }

        double term() {
            double v = factor();
            while (pos < s.length()) {
                char c = s.charAt(pos);
                if (c == '×' || c == '*') {
                    pos++;
                    v *= factor();
                } else if (c == '÷' || c == '/') {
                    pos++;
                    double d = factor();
                    if (d == 0) throw new IllegalArgumentException("divide by zero");
                    v /= d;
                } else {
                    break;
                }
            }
            return v;
        }

        double factor() {
            if (pos >= s.length()) throw new IllegalArgumentException("unexpected end");
            char c = s.charAt(pos);
            if (c == '−' || c == '-') {
                pos++;
                return -factor();
            }
            if (c == '+') {
                pos++;
                return factor();
            }
            int start = pos;
            while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) pos++;
            if (start == pos) throw new IllegalArgumentException("expected a number");
            double v = Double.parseDouble(s.substring(start, pos));
            while (pos < s.length() && s.charAt(pos) == '%') {
                pos++;
                v /= 100;
            }
            return v;
        }
    }
}
