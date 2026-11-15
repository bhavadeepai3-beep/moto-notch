package com.motonotch

/** Tiny expression evaluator: + - * / parentheses, unary minus, decimals. */
object Calc {
    fun eval(input: String): Double {
        val s = input.replace('×', '*').replace('÷', '/').replace(" ", "")
        val p = Parser(s)
        val v = p.expr()
        if (p.i != s.length) error("bad expression")
        return v
    }

    fun format(v: Double): String =
        if (v == Math.floor(v) && Math.abs(v) < 1e15) v.toLong().toString()
        else String.format(java.util.Locale.US, "%.10f", v).trimEnd('0').trimEnd('.')

    private class Parser(val s: String) {
        var i = 0

        fun expr(): Double {
            var v = term()
            while (i < s.length && (s[i] == '+' || s[i] == '-')) {
                val op = s[i++]
                val t = term()
                v = if (op == '+') v + t else v - t
            }
            return v
        }

        fun term(): Double {
            var v = factor()
            while (i < s.length && (s[i] == '*' || s[i] == '/')) {
                val op = s[i++]
                val f = factor()
                v = if (op == '*') v * f else v / f
            }
            return v
        }

        fun factor(): Double {
            if (i < s.length && s[i] == '-') { i++; return -factor() }
            if (i < s.length && s[i] == '(') {
                i++
                val v = expr()
                if (i < s.length && s[i] == ')') i++ else error("missing )")
                return v
            }
            val st = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            if (st == i) error("number expected")
            return s.substring(st, i).toDouble()
        }
    }
}
