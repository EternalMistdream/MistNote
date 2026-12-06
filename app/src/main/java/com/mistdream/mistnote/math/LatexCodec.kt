package com.mistdream.mistnote.math

object LatexCodec {

    private val greekMap = mapOf(
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ",
        "epsilon" to "ϵ", "varepsilon" to "ε", "zeta" to "ζ", "eta" to "η",
        "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ",
        "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ",
        "pi" to "π", "varpi" to "ϖ", "rho" to "ρ", "varrho" to "ϱ",
        "sigma" to "σ", "varsigma" to "ς", "tau" to "τ",
        "upsilon" to "υ", "phi" to "ϕ", "varphi" to "φ", "chi" to "χ",
        "psi" to "ψ", "omega" to "ω",
        "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ",
        "Xi" to "Ξ", "Pi" to "Π", "Sigma" to "Σ", "Upsilon" to "Υ",
        "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω"
    )

    private val blackboardBoldMap = mapOf(
        "R" to "ℝ", "N" to "ℕ", "Z" to "ℤ", "Q" to "ℚ",
        "C" to "ℂ", "E" to "𝔼", "P" to "ℙ", "F" to "𝔽", "H" to "ℍ"
    )

    /**
     * Comprehensive LaTeX + AMSmath / AMSsymb command table (including \implies, \iff, \impliedby,
     * evolution/chemical arrows, logic, set theory, geometry, and relational symbols).
     */
    private val operatorCommands = mapOf(
        // Implication & Equivalence Arrows
        "implies" to ("⟹" to SymKind.RELATION),
        "Longrightarrow" to ("⟹" to SymKind.RELATION),
        "impliedby" to ("⟸" to SymKind.RELATION),
        "Longleftarrow" to ("⟸" to SymKind.RELATION),
        "iff" to ("⟺" to SymKind.RELATION),
        "Longleftrightarrow" to ("⟺" to SymKind.RELATION),
        "Rightarrow" to ("⇒" to SymKind.RELATION),
        "Leftarrow" to ("⇐" to SymKind.RELATION),
        "Leftrightarrow" to ("⇔" to SymKind.RELATION),
        "nRightarrow" to ("⇏" to SymKind.RELATION),
        "nLeftarrow" to ("⇍" to SymKind.RELATION),
        "nLeftrightarrow" to ("⇎" to SymKind.RELATION),

        // Single & Long & Harpoon Arrows
        "to" to ("→" to SymKind.RELATION),
        "rightarrow" to ("→" to SymKind.RELATION),
        "leftarrow" to ("←" to SymKind.RELATION),
        "gets" to ("←" to SymKind.RELATION),
        "leftrightarrow" to ("↔" to SymKind.RELATION),
        "longrightarrow" to ("⟶" to SymKind.RELATION),
        "longleftarrow" to ("⟵" to SymKind.RELATION),
        "longleftrightarrow" to ("⟷" to SymKind.RELATION),
        "mapsto" to ("↦" to SymKind.RELATION),
        "longmapsto" to ("⟼" to SymKind.RELATION),
        "rightleftharpoons" to ("⇌" to SymKind.RELATION),
        "hookrightarrow" to ("↪" to SymKind.RELATION),
        "hookleftarrow" to ("↩" to SymKind.RELATION),
        "twoheadrightarrow" to ("↠" to SymKind.RELATION),
        "nrightarrow" to ("↛" to SymKind.RELATION),
        "nleftarrow" to ("↚" to SymKind.RELATION),
        "uparrow" to ("↑" to SymKind.SYMBOL),
        "downarrow" to ("↓" to SymKind.SYMBOL),
        "updownarrow" to ("↕" to SymKind.SYMBOL),
        "Uparrow" to ("⇑" to SymKind.SYMBOL),
        "Downarrow" to ("⇓" to SymKind.SYMBOL),
        "nearrow" to ("↗" to SymKind.RELATION),
        "searrow" to ("↘" to SymKind.RELATION),
        "swarrow" to ("↙" to SymKind.RELATION),
        "nwarrow" to ("↖" to SymKind.RELATION),

        // Arithmetic & Binary Operators
        "times" to ("×" to SymKind.OPERATOR),
        "div" to ("÷" to SymKind.OPERATOR),
        "cdot" to ("·" to SymKind.OPERATOR),
        "centerdot" to ("·" to SymKind.OPERATOR),
        "pm" to ("±" to SymKind.OPERATOR),
        "mp" to ("∓" to SymKind.OPERATOR),
        "oplus" to ("⊕" to SymKind.OPERATOR),
        "ominus" to ("⊖" to SymKind.OPERATOR),
        "otimes" to ("⊗" to SymKind.OPERATOR),
        "odot" to ("⊙" to SymKind.OPERATOR),
        "circ" to ("∘" to SymKind.OPERATOR),
        "bullet" to ("•" to SymKind.OPERATOR),
        "star" to ("⋆" to SymKind.OPERATOR),
        "ast" to ("∗" to SymKind.OPERATOR),
        "setminus" to ("∖" to SymKind.OPERATOR),
        "backslash" to ("∖" to SymKind.OPERATOR),

        // Relations & Comparisons
        "le" to ("≤" to SymKind.RELATION),
        "leq" to ("≤" to SymKind.RELATION),
        "leqslant" to ("⩽" to SymKind.RELATION),
        "ge" to ("≥" to SymKind.RELATION),
        "geq" to ("≥" to SymKind.RELATION),
        "geqslant" to ("⩾" to SymKind.RELATION),
        "neq" to ("≠" to SymKind.RELATION),
        "ne" to ("≠" to SymKind.RELATION),
        "ll" to ("≪" to SymKind.RELATION),
        "gg" to ("≫" to SymKind.RELATION),
        "approx" to ("≈" to SymKind.RELATION),
        "sim" to ("∼" to SymKind.RELATION),
        "simeq" to ("≃" to SymKind.RELATION),
        "cong" to ("≅" to SymKind.RELATION),
        "equiv" to ("≡" to SymKind.RELATION),
        "propto" to ("∝" to SymKind.RELATION),
        "varpropto" to ("∝" to SymKind.RELATION),
        "triangleq" to ("≜" to SymKind.RELATION),
        "doteq" to ("≐" to SymKind.RELATION),
        "asymp" to ("≍" to SymKind.RELATION),
        "mid" to ("∣" to SymKind.RELATION),
        "nmid" to ("∤" to SymKind.RELATION),
        "parallel" to ("∥" to SymKind.RELATION),
        "perp" to ("⊥" to SymKind.RELATION),

        // Set Theory & Logic
        "therefore" to ("∴" to SymKind.RELATION),
        "because" to ("∵" to SymKind.RELATION),
        "in" to ("∈" to SymKind.RELATION),
        "notin" to ("∉" to SymKind.RELATION),
        "ni" to ("∋" to SymKind.RELATION),
        "owns" to ("∋" to SymKind.RELATION),
        "subset" to ("⊂" to SymKind.RELATION),
        "supset" to ("⊃" to SymKind.RELATION),
        "subseteq" to ("⊆" to SymKind.RELATION),
        "supseteq" to ("⊇" to SymKind.RELATION),
        "subsetneq" to ("⊊" to SymKind.RELATION),
        "supsetneq" to ("⊋" to SymKind.RELATION),
        "cup" to ("∪" to SymKind.OPERATOR),
        "cap" to ("∩" to SymKind.OPERATOR),
        "sqcup" to ("⊔" to SymKind.OPERATOR),
        "sqcap" to ("⊓" to SymKind.OPERATOR),
        "forall" to ("∀" to SymKind.SYMBOL),
        "exists" to ("∃" to SymKind.SYMBOL),
        "nexists" to ("∄" to SymKind.SYMBOL),
        "neg" to ("¬" to SymKind.SYMBOL),
        "lnot" to ("¬" to SymKind.SYMBOL),
        "land" to ("∧" to SymKind.OPERATOR),
        "wedge" to ("∧" to SymKind.OPERATOR),
        "lor" to ("∨" to SymKind.OPERATOR),
        "vee" to ("∨" to SymKind.OPERATOR),
        "top" to ("⊤" to SymKind.SYMBOL),
        "bot" to ("⊥" to SymKind.SYMBOL),
        "vdash" to ("⊢" to SymKind.RELATION),
        "models" to ("⊨" to SymKind.RELATION),

        // Calculus, Physics, Geometry & Misc
        "infty" to ("∞" to SymKind.SYMBOL),
        "partial" to ("∂" to SymKind.SYMBOL),
        "nabla" to ("∇" to SymKind.SYMBOL),
        "emptyset" to ("∅" to SymKind.SYMBOL),
        "varnothing" to ("∅" to SymKind.SYMBOL),
        "angle" to ("∠" to SymKind.SYMBOL),
        "triangle" to ("△" to SymKind.SYMBOL),
        "bigtriangleup" to ("△" to SymKind.SYMBOL),
        "diamond" to ("◇" to SymKind.SYMBOL),
        "hbar" to ("ℏ" to SymKind.SYMBOL),
        "ell" to ("ℓ" to SymKind.SYMBOL),
        "aleph" to ("ℵ" to SymKind.SYMBOL),
        "Re" to ("ℜ" to SymKind.SYMBOL),
        "Im" to ("ℑ" to SymKind.SYMBOL),
        "wp" to ("℘" to SymKind.SYMBOL),
        "degree" to ("°" to SymKind.SYMBOL),
        "prime" to ("′" to SymKind.SYMBOL),
        "checkmark" to ("✓" to SymKind.SYMBOL),
        "dots" to ("…" to SymKind.SYMBOL),
        "ldots" to ("…" to SymKind.SYMBOL),
        "cdots" to ("⋯" to SymKind.SYMBOL),
        "vdots" to ("⋮" to SymKind.SYMBOL),
        "vdot" to ("⋮" to SymKind.SYMBOL),
        "ddots" to ("⋱" to SymKind.SYMBOL),
        "iddots" to ("⋰" to SymKind.SYMBOL)
    )

    private val knownFunctions = setOf(
        "sin", "cos", "tan", "cot", "sec", "csc",
        "arcsin", "arccos", "arctan", "sinh", "cosh", "tanh",
        "ln", "log", "exp", "max", "min", "sup", "inf", "det", "gcd", "arg", "dim", "ker"
    )

    fun toLatex(slot: MathSlot): String {
        if (slot.nodes.isEmpty()) return ""
        val parts = slot.nodes.map { nodeToLatex(it) }
        return joinCleanly(parts)
    }

    private fun nodeToLatex(node: MathNode): String = when (node) {
        is MathNode.Sym -> node.latex
        is MathNode.Fraction -> "\\frac{${toLatex(node.numerator)}}{${toLatex(node.denominator)}}"
        is MathNode.Radical -> {
            val deg = node.degree?.let { toLatex(it) }
            if (!deg.isNullOrBlank()) {
                "\\sqrt[$deg]{${toLatex(node.radicand)}}"
            } else {
                "\\sqrt{${toLatex(node.radicand)}}"
            }
        }
        is MathNode.Scripts -> {
            val baseStr = when {
                node.base.nodes.isEmpty() -> "{}"
                node.base.nodes.size == 1 && node.base.nodes[0] is MathNode.Sym -> toLatex(node.base)
                else -> "{${toLatex(node.base)}}"
            }
            val subPart = node.subscript?.let { "_{${toLatex(it)}}" }.orEmpty()
            val supPart = node.superscript?.let { "^{${toLatex(it)}}" }.orEmpty()
            "$baseStr$subPart$supPart"
        }
        is MathNode.Integral -> {
            val cmd = when (node.style) {
                IntegralStyle.DEFINITE, IntegralStyle.INDEFINITE -> "\\int"
                IntegralStyle.DOUBLE -> "\\iint"
                IntegralStyle.CONTOUR -> "\\oint"
            }
            val low = node.lower?.let { toLatex(it) }?.takeIf { it.isNotBlank() || node.style == IntegralStyle.DEFINITE }
                ?.let { "_{$it}" }.orEmpty()
            val up = node.upper?.let { toLatex(it) }?.takeIf { it.isNotBlank() || node.style == IntegralStyle.DEFINITE }
                ?.let { "^{$it}" }.orEmpty()
            val body = toLatex(node.integrand)
            val dv = node.diffVar?.let { toLatex(it) }?.takeIf { it.isNotBlank() }?.let { " \\, d$it" }.orEmpty()
            "$cmd$low$up $body$dv".trim()
        }
        is MathNode.BigOperator -> {
            val cmd = when (node.op) {
                BigOpType.SUM -> "\\sum"
                BigOpType.PROD -> "\\prod"
                BigOpType.UNION -> "\\bigcup"
                BigOpType.INTERSECT -> "\\bigcap"
            }
            "${cmd}_{${toLatex(node.lower)}}^{${toLatex(node.upper)}} ${toLatex(node.body)}".trim()
        }
        is MathNode.Limit -> {
            "\\lim_{${toLatex(node.variable)} \\to ${toLatex(node.target)}} ${toLatex(node.body)}".trim()
        }
        is MathNode.Delimited -> {
            if (node.left.isEmpty() && node.right.isEmpty()) {
                toLatex(node.body)
            } else {
                val l = escapeDelimiter(node.left, isLeft = true)
                val r = escapeDelimiter(node.right, isLeft = false)
                "$l ${toLatex(node.body)} $r".trim()
            }
        }
        is MathNode.FuncApply -> {
            val sub = node.subscript?.let { "_{${toLatex(it)}}" }.orEmpty()
            "\\${node.funcName}$sub(${toLatex(node.argument)})"
        }
        is MathNode.Matrix -> {
            if (node.bracket == MatrixBracket.BINOM) {
                val top = node.rows.getOrNull(0)?.getOrNull(0)?.let { toLatex(it) }.orEmpty()
                val bot = node.rows.getOrNull(1)?.getOrNull(0)?.let { toLatex(it) }.orEmpty()
                "\\binom{$top}{$bot}"
            } else {
                val env = when (node.bracket) {
                    MatrixBracket.PAREN -> "pmatrix"
                    MatrixBracket.SQUARE -> "bmatrix"
                    MatrixBracket.PIPE -> "vmatrix"
                    MatrixBracket.BRACE -> "Bmatrix"
                    MatrixBracket.BINOM -> "pmatrix"
                }
                val rowsStr = node.rows.joinToString(" \\\\ ") { row ->
                    row.joinToString(" & ") { cell -> toLatex(cell) }
                }
                "\\begin{$env} $rowsStr \\end{$env}"
            }
        }
        is MathNode.PiecewiseCases -> {
            val rowsStr = node.branches.joinToString(" \\\\ ") { (expr, cond) ->
                val c = toLatex(cond)
                if (c.isNotBlank()) "${toLatex(expr)} & $c" else toLatex(expr)
            }
            "\\begin{cases} $rowsStr \\end{cases}"
        }
        is MathNode.Accent -> {
            val cmd = when (node.kind) {
                AccentKind.VEC -> "\\vec"
                AccentKind.BAR -> "\\overline"
                AccentKind.HAT -> "\\hat"
                AccentKind.TILDE -> "\\tilde"
                AccentKind.DOT -> "\\dot"
                AccentKind.DDOT -> "\\ddot"
                AccentKind.DDDOT -> "\\dddot"
            }
            "$cmd{${toLatex(node.base)}}"
        }
        is MathNode.ExtensibleArrow -> {
            val cmd = when (node.kind) {
                ExtArrowKind.RIGHT_SINGLE -> "\\xrightarrow"
                ExtArrowKind.LEFT_SINGLE -> "\\xleftarrow"
                ExtArrowKind.RIGHT_DOUBLE -> "\\xRightarrow"
            }
            val subStr = node.below?.let { toLatex(it) }?.takeIf { it.isNotBlank() }?.let { "[$it]" }.orEmpty()
            "$cmd$subStr{${toLatex(node.above)}}"
        }
    }

    private fun escapeDelimiter(d: String, isLeft: Boolean): String = when (d) {
        "(" -> "("
        ")" -> ")"
        "[" -> "["
        "]" -> "]"
        "|" -> "|"
        "{" -> "\\left\\{"
        "}" -> "\\right\\}"
        "‖" -> "\\|"
        else -> if (isLeft) "\\left$d" else "\\right$d"
    }

    private fun joinCleanly(parts: List<String>): String {
        val sb = StringBuilder()
        for (part in parts) {
            if (part.isEmpty()) continue
            if (sb.isNotEmpty()) {
                val endsWithLatexCmd = sb.lastIndexOf('\\').let { bs ->
                    bs >= 0 && bs < sb.length - 1 && sb.substring(bs + 1).all { it in 'a'..'z' || it in 'A'..'Z' }
                }
                val nextFirst = part.first()
                // Always separate trailing ASCII LaTeX command name (e.g. \implies) from following letter/digit/CJK
                val needSpace = endsWithLatexCmd && (nextFirst.isLetterOrDigit() || nextFirst.code > 127)
                if (needSpace) sb.append(' ')
            }
            sb.append(part)
        }
        return sb.toString()
    }

    fun parseLatex(raw: String): MathSlot {
        val parser = Parser(raw.trim())
        return parser.parseSlotUntil(stopAtBrace = false)
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun parseSlotUntil(stopAtBrace: Boolean): MathSlot {
            val nodes = mutableListOf<MathNode>()
            while (pos < src.length) {
                skipSpaces()
                if (pos >= src.length) break
                val ch = src[pos]
                if (stopAtBrace && ch == '}') break

                when (ch) {
                    '{' -> {
                        pos++
                        val groupSlot = parseSlotUntil(stopAtBrace = true)
                        if (pos < src.length && src[pos] == '}') pos++
                        if (peekScript()) {
                            nodes.add(attachScripts(groupSlot))
                        } else {
                            nodes.addAll(groupSlot.nodes)
                        }
                    }
                    '}' -> {
                        if (stopAtBrace) break else pos++
                    }
                    '^', '_' -> {
                        val prev = nodes.removeLastOrNull()
                        val baseSlot = if (prev != null) MathSlot(nodes = listOf(prev)) else MathSlot()
                        nodes.add(attachScripts(baseSlot))
                    }
                    '(' -> {
                        pos++
                        val inner = parseDelimitedBody(')')
                        val node = MathNode.Delimited("(", ")", inner)
                        nodes.add(if (peekScript()) attachScripts(MathSlot(nodes = listOf(node))) else node)
                    }
                    '[' -> {
                        pos++
                        val inner = parseDelimitedBody(']')
                        val node = MathNode.Delimited("[", "]", inner)
                        nodes.add(if (peekScript()) attachScripts(MathSlot(nodes = listOf(node))) else node)
                    }
                    '\\' -> {
                        val parsed = parseCommand()
                        if (parsed != null) {
                            if (parsed !is MathNode.Integral &&
                                parsed !is MathNode.BigOperator &&
                                parsed !is MathNode.Limit &&
                                peekScript()
                            ) {
                                nodes.add(attachScripts(MathSlot(nodes = listOf(parsed))))
                            } else {
                                nodes.add(parsed)
                            }
                        }
                    }
                    else -> {
                        pos++
                        val sym = charToSym(ch)
                        if (peekScript()) {
                            nodes.add(attachScripts(MathSlot(nodes = listOf(sym))))
                        } else {
                            nodes.add(sym)
                        }
                    }
                }
            }
            return simplifyIntegralDiffVar(MathSlot(nodes = nodes))
        }

        private fun simplifyIntegralDiffVar(slot: MathSlot): MathSlot {
            val list = slot.nodes.toMutableList()
            var i = 0
            while (i < list.size) {
                val n = list[i]
                if (n is MathNode.Integral && n.integrand.nodes.isEmpty() && i + 1 < list.size) {
                    val bodyNodes = mutableListOf<MathNode>()
                    var diffSlot: MathSlot? = n.diffVar
                    var j = i + 1
                    while (j < list.size) {
                        val cur = list[j]
                        if (cur is MathNode.Sym && cur.latex == "=") break
                        if (cur is MathNode.Sym && cur.display == "d" && j + 1 < list.size) {
                            val nextSym = list[j + 1]
                            if (nextSym is MathNode.Sym && (nextSym.kind == SymKind.VARIABLE || nextSym.kind == SymKind.GREEK)) {
                                diffSlot = MathSlot(nodes = listOf(nextSym))
                                j += 2
                                break
                            }
                        }
                        if (cur is MathNode.Sym && cur.display.startsWith("d") && cur.display.length == 2 && cur.kind == SymKind.VARIABLE) {
                            val v = cur.display.substring(1)
                            diffSlot = MathSlot(nodes = listOf(MathNode.Sym(v, v, SymKind.VARIABLE)))
                            j += 1
                            break
                        }
                        bodyNodes.add(cur)
                        j++
                    }
                    val updatedIntegral = n.copy(
                        integrand = MathSlot(nodes = bodyNodes),
                        diffVar = diffSlot
                    )
                    for (k in j - 1 downTo i + 1) list.removeAt(k)
                    list[i] = updatedIntegral
                }
                i++
            }
            return slot.copy(nodes = list)
        }

        private fun parseDelimitedBody(closing: Char): MathSlot {
            val nodes = mutableListOf<MathNode>()
            while (pos < src.length) {
                skipSpaces()
                if (pos >= src.length) break
                if (src[pos] == closing) {
                    pos++
                    break
                }
                if (src.startsWith("\\right", pos)) {
                    pos += 6
                    skipSpaces()
                    if (pos < src.length) pos++
                    break
                }
                val ch = src[pos]
                if (ch == '}') break
                val single = parseSingleAtom()
                if (single != null) {
                    if (single !is MathNode.Integral && single !is MathNode.BigOperator && single !is MathNode.Limit && peekScript()) {
                        nodes.add(attachScripts(MathSlot(nodes = listOf(single))))
                    } else {
                        nodes.add(single)
                    }
                }
            }
            return simplifyIntegralDiffVar(MathSlot(nodes = nodes))
        }

        private fun parseSingleAtom(): MathNode? {
            skipSpaces()
            if (pos >= src.length) return null
            return when (src[pos]) {
                '{' -> {
                    pos++
                    val s = parseSlotUntil(stopAtBrace = true)
                    if (pos < src.length && src[pos] == '}') pos++
                    if (s.nodes.size == 1) s.nodes[0] else MathNode.Delimited("", "", s)
                }
                '(' -> {
                    pos++
                    MathNode.Delimited("(", ")", parseDelimitedBody(')'))
                }
                '[' -> {
                    pos++
                    MathNode.Delimited("[", "]", parseDelimitedBody(']'))
                }
                '\\' -> parseCommand()
                '^', '_' -> attachScripts(MathSlot())
                else -> {
                    val ch = src[pos++]
                    charToSym(ch)
                }
            }
        }

        private fun parseAtomWithOptionalScripts(): MathNode? {
            val atom = parseSingleAtom() ?: return null
            return if (atom !is MathNode.Integral && atom !is MathNode.BigOperator && atom !is MathNode.Limit && peekScript()) {
                attachScripts(MathSlot(nodes = listOf(atom)))
            } else {
                atom
            }
        }

        private fun peekScript(): Boolean {
            val saved = pos
            skipSpaces()
            val has = pos < src.length && (src[pos] == '^' || src[pos] == '_')
            pos = saved
            return has
        }

        private fun attachScripts(base: MathSlot): MathNode.Scripts {
            var sup: MathSlot? = null
            var sub: MathSlot? = null
            while (true) {
                skipSpaces()
                if (pos >= src.length) break
                when (src[pos]) {
                    '^' -> {
                        pos++
                        sup = readBraceOrSingleSlot()
                    }
                    '_' -> {
                        pos++
                        sub = readBraceOrSingleSlot()
                    }
                    else -> break
                }
            }
            return MathNode.Scripts(base = base, superscript = sup, subscript = sub)
        }

        private fun readBraceOrSingleSlot(): MathSlot {
            skipSpaces()
            if (pos >= src.length) return MathSlot()
            return if (src[pos] == '{') {
                pos++
                val slot = parseSlotUntil(stopAtBrace = true)
                if (pos < src.length && src[pos] == '}') pos++
                slot
            } else {
                val atom = parseSingleAtom()
                MathSlot(nodes = listOfNotNull(atom))
            }
        }

        private fun readOptionalBracketSlot(): MathSlot? {
            skipSpaces()
            if (pos < src.length && src[pos] == '[') {
                pos++
                return parseDelimitedBody(']')
            }
            return null
        }

        private fun parseCommand(): MathNode? {
            pos++ // skip '\'
            if (pos >= src.length) return null
            // Note: ONLY ASCII letters form LaTeX command names (`\implies苔` must stop command name right before `苔`!)
            val firstCh = src[pos]
            if (!(firstCh in 'a'..'z' || firstCh in 'A'..'Z')) {
                pos++
                return when (firstCh) {
                    ',', ';', ':', '!', ' ' -> null
                    '{', '}' -> MathNode.Sym(firstCh.toString(), "\\$firstCh", SymKind.SYMBOL)
                    '|' -> MathNode.Sym("‖", "\\|", SymKind.SYMBOL)
                    else -> MathNode.Sym(firstCh.toString(), "\\$firstCh", SymKind.SYMBOL)
                }
            }
            val start = pos
            while (pos < src.length && (src[pos] in 'a'..'z' || src[pos] in 'A'..'Z')) pos++
            val cmd = src.substring(start, pos)

            return when (cmd) {
                "square", "placeholder", "Box" -> null
                "quad", "qquad", "displaystyle", "textstyle", "limits", "nolimits", "smallskip", "medskip" -> null
                "frac", "dfrac", "tfrac", "cfrac" -> {
                    val num = readBraceOrSingleSlot()
                    val den = readBraceOrSingleSlot()
                    MathNode.Fraction(num, den)
                }
                "binom", "dbinom", "tbinom" -> {
                    val top = readBraceOrSingleSlot()
                    val bot = readBraceOrSingleSlot()
                    MathNode.Matrix(MatrixBracket.BINOM, listOf(listOf(top), listOf(bot)))
                }
                "sqrt" -> {
                    val deg = readOptionalBracketSlot()
                    val rad = readBraceOrSingleSlot()
                    MathNode.Radical(deg, rad)
                }
                "xrightarrow", "xleftarrow", "xRightarrow" -> {
                    val kind = when (cmd) {
                        "xleftarrow" -> ExtArrowKind.LEFT_SINGLE
                        "xRightarrow" -> ExtArrowKind.RIGHT_DOUBLE
                        else -> ExtArrowKind.RIGHT_SINGLE
                    }
                    val below = readOptionalBracketSlot()
                    val above = readBraceOrSingleSlot()
                    MathNode.ExtensibleArrow(kind = kind, above = above, below = below)
                }
                "mathbb" -> {
                    val inner = readBraceOrSingleSlot()
                    val rawKey = inner.nodes.joinToString("") { (it as? MathNode.Sym)?.display.orEmpty() }
                    val mapped = blackboardBoldMap[rawKey] ?: rawKey
                    MathNode.Sym(mapped, "\\mathbb{$rawKey}", SymKind.SYMBOL)
                }
                "int", "iint", "oint" -> {
                    val style = when (cmd) {
                        "iint" -> IntegralStyle.DOUBLE
                        "oint" -> IntegralStyle.CONTOUR
                        else -> IntegralStyle.DEFINITE
                    }
                    var lower: MathSlot? = null
                    var upper: MathSlot? = null
                    while (peekScript()) {
                        skipSpaces()
                        if (src[pos] == '_') {
                            pos++
                            lower = readBraceOrSingleSlot()
                        } else if (src[pos] == '^') {
                            pos++
                            upper = readBraceOrSingleSlot()
                        }
                    }
                    val actualStyle = if (cmd == "int" && lower == null && upper == null) {
                        IntegralStyle.INDEFINITE
                    } else {
                        style
                    }
                    MathNode.Integral(
                        style = actualStyle,
                        lower = lower ?: if (actualStyle == IntegralStyle.DEFINITE) MathSlot() else null,
                        upper = upper ?: if (actualStyle == IntegralStyle.DEFINITE) MathSlot() else null,
                        integrand = MathSlot(),
                        diffVar = null
                    )
                }
                "sum", "prod", "bigcup", "bigcap" -> {
                    val op = when (cmd) {
                        "prod" -> BigOpType.PROD
                        "bigcup" -> BigOpType.UNION
                        "bigcap" -> BigOpType.INTERSECT
                        else -> BigOpType.SUM
                    }
                    var lower = MathSlot()
                    var upper = MathSlot()
                    while (peekScript()) {
                        skipSpaces()
                        if (src[pos] == '_') {
                            pos++
                            lower = readBraceOrSingleSlot()
                        } else if (src[pos] == '^') {
                            pos++
                            upper = readBraceOrSingleSlot()
                        }
                    }
                    val bodyAtom = parseAtomWithOptionalScripts()
                    MathNode.BigOperator(op, lower, upper, MathSlot(nodes = listOfNotNull(bodyAtom)))
                }
                "lim" -> {
                    var varSlot = MathSlot(nodes = listOf(MathNode.Sym("x", "x", SymKind.VARIABLE)))
                    var targetSlot = MathSlot()
                    skipSpaces()
                    if (pos < src.length && src[pos] == '_') {
                        pos++
                        val sub = readBraceOrSingleSlot()
                        val arrowIdx = sub.nodes.indexOfFirst { it is MathNode.Sym && (it.display == "→" || it.display == "⟶") }
                        if (arrowIdx >= 0) {
                            varSlot = MathSlot(nodes = sub.nodes.subList(0, arrowIdx))
                            targetSlot = MathSlot(nodes = sub.nodes.subList(arrowIdx + 1, sub.nodes.size))
                        } else {
                            varSlot = sub
                        }
                    }
                    val bodyAtom = parseAtomWithOptionalScripts()
                    MathNode.Limit(varSlot, targetSlot, MathSlot(nodes = listOfNotNull(bodyAtom)))
                }
                "vec", "overrightarrow", "overline", "bar", "hat", "widehat", "tilde", "widetilde", "dot", "ddot", "dddot" -> {
                    val kind = when (cmd) {
                        "vec", "overrightarrow" -> AccentKind.VEC
                        "overline", "bar" -> AccentKind.BAR
                        "hat", "widehat" -> AccentKind.HAT
                        "tilde", "widetilde" -> AccentKind.TILDE
                        "ddot" -> AccentKind.DDOT
                        "dddot" -> AccentKind.DDDOT
                        else -> AccentKind.DOT
                    }
                    MathNode.Accent(kind, readBraceOrSingleSlot())
                }
                "left" -> {
                    skipSpaces()
                    val leftCh = if (pos < src.length) {
                        if (src[pos] == '\\' && pos + 1 < src.length) {
                            pos += 2
                            src[pos - 1].toString()
                        } else {
                            src[pos++].toString()
                        }
                    } else "("
                    val rightMatch = when (leftCh) {
                        "(" -> ')'
                        "[" -> ']'
                        "{" -> '}'
                        else -> '|'
                    }
                    val body = parseDelimitedBody(rightMatch)
                    val rightStr = when (leftCh) {
                        "(" -> ")"
                        "[" -> "]"
                        "{" -> "}"
                        else -> leftCh
                    }
                    MathNode.Delimited(leftCh, rightStr, body)
                }
                "begin" -> {
                    val envSlot = readBraceOrSingleSlot()
                    val envName = envSlot.nodes.joinToString("") { (it as? MathNode.Sym)?.display.orEmpty() }
                    val endMarker = "\\end{$envName}"
                    val endIdx = src.indexOf(endMarker, pos)
                    val innerText = if (endIdx >= 0) {
                        val s = src.substring(pos, endIdx)
                        pos = endIdx + endMarker.length
                        s
                    } else {
                        val s = src.substring(pos)
                        pos = src.length
                        s
                    }
                    val rawRows = innerText.split("\\\\").map { it.trim() }.filter { it.isNotEmpty() }
                    if (envName == "cases") {
                        val branches = rawRows.map { rowStr ->
                            val cols = rowStr.split("&")
                            val expr = parseLatex(cols.getOrNull(0).orEmpty())
                            val cond = parseLatex(cols.getOrNull(1).orEmpty())
                            expr to cond
                        }.ifEmpty { listOf(MathSlot() to MathSlot()) }
                        MathNode.PiecewiseCases(branches)
                    } else {
                        val bracket = when (envName) {
                            "bmatrix" -> MatrixBracket.SQUARE
                            "vmatrix" -> MatrixBracket.PIPE
                            "Bmatrix" -> MatrixBracket.BRACE
                            else -> MatrixBracket.PAREN
                        }
                        val parsedRows = rawRows.map { rowStr ->
                            rowStr.split("&").map { cellStr -> parseLatex(cellStr) }
                        }.ifEmpty { listOf(listOf(MathSlot(), MathSlot()), listOf(MathSlot(), MathSlot())) }
                        val maxCols = parsedRows.maxOf { it.size }.coerceAtLeast(1)
                        val normalized = parsedRows.map { r ->
                            if (r.size < maxCols) r + List(maxCols - r.size) { MathSlot() } else r
                        }
                        MathNode.Matrix(bracket, normalized)
                    }
                }
                "text", "mathrm", "mathbf", "textit", "textbf", "mathcal", "operatorname" -> {
                    readBraceOrSingleSlot().let { s ->
                        if (s.nodes.size == 1) s.nodes[0] else MathNode.Delimited("", "", s)
                    }
                }
                else -> {
                    when {
                        greekMap.containsKey(cmd) -> {
                            MathNode.Sym(greekMap.getValue(cmd), "\\$cmd", SymKind.GREEK)
                        }
                        operatorCommands.containsKey(cmd) -> {
                            val (disp, kind) = operatorCommands.getValue(cmd)
                            MathNode.Sym(disp, "\\$cmd", kind)
                        }
                        knownFunctions.contains(cmd) -> {
                            var sub: MathSlot? = null
                            skipSpaces()
                            if (pos < src.length && src[pos] == '_') {
                                pos++
                                sub = readBraceOrSingleSlot()
                            }
                            skipSpaces()
                            if (pos < src.length && src[pos] == '(') {
                                pos++
                                val arg = parseDelimitedBody(')')
                                MathNode.FuncApply(cmd, sub, arg)
                            } else {
                                val argAtom = parseAtomWithOptionalScripts()
                                MathNode.FuncApply(cmd, sub, MathSlot(nodes = listOfNotNull(argAtom)))
                            }
                        }
                        else -> MathNode.Sym(cmd, "\\$cmd", SymKind.SYMBOL)
                    }
                }
            }
        }

        private fun charToSym(ch: Char): MathNode.Sym = when {
            ch.isDigit() || ch == '.' -> MathNode.Sym(ch.toString(), ch.toString(), SymKind.NUMBER)
            Character.UnicodeScript.of(ch.code) == Character.UnicodeScript.HAN -> {
                MathNode.Sym(ch.toString(), ch.toString(), SymKind.SYMBOL)
            }
            ch.isLetter() -> MathNode.Sym(ch.toString(), ch.toString(), SymKind.VARIABLE)
            ch in charArrayOf('+', '-', '*', '/') -> {
                val disp = if (ch == '-') "−" else ch.toString()
                MathNode.Sym(disp, ch.toString(), SymKind.OPERATOR)
            }
            ch in charArrayOf('=', '<', '>') -> MathNode.Sym(ch.toString(), ch.toString(), SymKind.RELATION)
            else -> MathNode.Sym(ch.toString(), ch.toString(), SymKind.SYMBOL)
        }

        private fun skipSpaces() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }
}
