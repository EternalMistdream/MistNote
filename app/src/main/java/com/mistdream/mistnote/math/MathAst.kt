package com.mistdream.mistnote.math

import java.util.concurrent.atomic.AtomicLong

private val slotIdGenerator = AtomicLong(1L)
fun nextSlotId(): String = "slot_${slotIdGenerator.getAndIncrement()}"

enum class SymKind {
    VARIABLE,
    NUMBER,
    OPERATOR,
    RELATION,
    GREEK,
    SYMBOL
}

enum class IntegralStyle {
    DEFINITE,
    INDEFINITE,
    DOUBLE,
    CONTOUR
}

enum class BigOpType {
    SUM,
    PROD,
    UNION,
    INTERSECT
}

enum class MatrixBracket {
    PAREN,
    SQUARE,
    PIPE,
    BRACE,
    BINOM
}

enum class AccentKind {
    VEC,
    BAR,
    HAT,
    TILDE,
    DOT,
    DDOT,
    DDDOT
}

enum class ExtArrowKind {
    RIGHT_SINGLE,
    LEFT_SINGLE,
    RIGHT_DOUBLE
}

data class MathSlot(
    val id: String = nextSlotId(),
    val nodes: List<MathNode> = emptyList()
) {
    fun childSlotsInOrder(): List<MathSlot> = nodes.flatMap { it.childSlots() }
}

sealed interface MathNode {
    fun childSlots(): List<MathSlot>

    data class Sym(
        val display: String,
        val latex: String,
        val kind: SymKind
    ) : MathNode {
        override fun childSlots(): List<MathSlot> = emptyList()
    }

    data class Fraction(
        val numerator: MathSlot = MathSlot(),
        val denominator: MathSlot = MathSlot()
    ) : MathNode {
        override fun childSlots(): List<MathSlot> = listOf(numerator, denominator)
    }

    data class Radical(
        val degree: MathSlot? = null,
        val radicand: MathSlot = MathSlot()
    ) : MathNode {
        override fun childSlots(): List<MathSlot> = listOfNotNull(degree, radicand)
    }

    data class Scripts(
        val base: MathSlot = MathSlot(),
        val superscript: MathSlot? = null,
        val subscript: MathSlot? = null
    ) : MathNode {
        override fun childSlots(): List<MathSlot> = listOfNotNull(base, subscript, superscript)
    }

    data class Integral(
        val style: IntegralStyle = IntegralStyle.DEFINITE,
        val lower: MathSlot? = MathSlot(),
        val upper: MathSlot? = MathSlot(),
        val integrand: MathSlot = MathSlot(),
        val diffVar: MathSlot? = MathSlot(nodes = listOf(Sym("x", "x", SymKind.VARIABLE)))
    ) : MathNode {
        override fun childSlots(): List<MathSlot> = listOfNotNull(lower, upper, integrand, diffVar)
    }

    data class BigOperator(
        val op: BigOpType = BigOpType.SUM,
        val lower: MathSlot = MathSlot(),
        val upper: MathSlot = MathSlot(),
        val body: MathSlot = MathSlot()
    ) : MathNode {
        override fun childSlots(): List<MathSlot> = listOf(lower, upper, body)
    }

    data class Limit(
        val variable: MathSlot = MathSlot(nodes = listOf(Sym("x", "x", SymKind.VARIABLE))),
        val target: MathSlot = MathSlot(),
        val body: MathSlot = MathSlot()
    ) : MathNode {
        override fun childSlots(): List<MathSlot> = listOf(variable, target, body)
    }

    data class Delimited(
        val left: String = "(",
        val right: String = ")",
        val body: MathSlot = MathSlot()
    ) : MathNode {
        override fun childSlots(): List<MathSlot> = listOf(body)
    }

    data class FuncApply(
        val funcName: String,
        val subscript: MathSlot? = null,
        val argument: MathSlot = MathSlot()
    ) : MathNode {
        override fun childSlots(): List<MathSlot> = listOfNotNull(subscript, argument)
    }

    data class Matrix(
        val bracket: MatrixBracket = MatrixBracket.PAREN,
        val rows: List<List<MathSlot>>
    ) : MathNode {
        override fun childSlots(): List<MathSlot> = rows.flatten()
    }

    data class PiecewiseCases(
        val branches: List<Pair<MathSlot, MathSlot>>
    ) : MathNode {
        override fun childSlots(): List<MathSlot> = branches.flatMap { listOf(it.first, it.second) }
    }

    data class Accent(
        val kind: AccentKind,
        val base: MathSlot = MathSlot()
    ) : MathNode {
        override fun childSlots(): List<MathSlot> = listOf(base)
    }

    data class ExtensibleArrow(
        val kind: ExtArrowKind = ExtArrowKind.RIGHT_SINGLE,
        val above: MathSlot = MathSlot(),
        val below: MathSlot? = null
    ) : MathNode {
        override fun childSlots(): List<MathSlot> = listOfNotNull(above, below)
    }
}

data class MathCursor(
    val slotId: String,
    val index: Int
)

data class MathEditorSnapshot(
    val root: MathSlot,
    val cursor: MathCursor
)

object MathTreeOps {

    fun collectAllSlots(slot: MathSlot, out: MutableList<MathSlot> = mutableListOf()): List<MathSlot> {
        out.add(slot)
        for (node in slot.nodes) {
            for (child in node.childSlots()) {
                collectAllSlots(child, out)
            }
        }
        return out
    }

    /**
     * Counts genuinely empty inner placeholder slots inside structured templates.
     * Returns 0 when root itself is empty or contains only filled symbols/slots.
     */
    fun countEmptySlots(slot: MathSlot): Int {
        if (slot.nodes.isEmpty()) return 0
        var empty = 0
        fun walk(s: MathSlot, isRoot: Boolean) {
            if (!isRoot && s.nodes.isEmpty()) empty++
            s.nodes.forEach { n -> n.childSlots().forEach { walk(it, false) } }
        }
        walk(slot, true)
        return empty
    }

    fun findSlot(root: MathSlot, slotId: String): MathSlot? {
        if (root.id == slotId) return root
        for (node in root.nodes) {
            for (child in node.childSlots()) {
                val found = findSlot(child, slotId)
                if (found != null) return found
            }
        }
        return null
    }

    data class ParentInfo(
        val parentSlot: MathSlot,
        val parentNodeIndex: Int,
        val parentNode: MathNode,
        val childSlotIndex: Int,
        val siblingSlots: List<MathSlot>
    )

    fun findParentInfo(root: MathSlot, targetSlotId: String): ParentInfo? {
        for ((nodeIdx, node) in root.nodes.withIndex()) {
            val children = node.childSlots()
            val childIdx = children.indexOfFirst { it.id == targetSlotId }
            if (childIdx >= 0) {
                return ParentInfo(root, nodeIdx, node, childIdx, children)
            }
            for (c in children) {
                val sub = findParentInfo(c, targetSlotId)
                if (sub != null) return sub
            }
        }
        return null
    }

    fun transformSlot(root: MathSlot, targetSlotId: String, transform: (MathSlot) -> MathSlot): MathSlot {
        if (root.id == targetSlotId) return transform(root)
        val updatedNodes = root.nodes.map { node ->
            transformNodeChildren(node, targetSlotId, transform)
        }
        return root.copy(nodes = updatedNodes)
    }

    private fun transformNodeChildren(
        node: MathNode,
        targetSlotId: String,
        transform: (MathSlot) -> MathSlot
    ): MathNode = when (node) {
        is MathNode.Sym -> node
        is MathNode.Fraction -> node.copy(
            numerator = transformSlot(node.numerator, targetSlotId, transform),
            denominator = transformSlot(node.denominator, targetSlotId, transform)
        )
        is MathNode.Radical -> node.copy(
            degree = node.degree?.let { transformSlot(it, targetSlotId, transform) },
            radicand = transformSlot(node.radicand, targetSlotId, transform)
        )
        is MathNode.Scripts -> node.copy(
            base = transformSlot(node.base, targetSlotId, transform),
            superscript = node.superscript?.let { transformSlot(it, targetSlotId, transform) },
            subscript = node.subscript?.let { transformSlot(it, targetSlotId, transform) }
        )
        is MathNode.Integral -> node.copy(
            lower = node.lower?.let { transformSlot(it, targetSlotId, transform) },
            upper = node.upper?.let { transformSlot(it, targetSlotId, transform) },
            integrand = transformSlot(node.integrand, targetSlotId, transform),
            diffVar = node.diffVar?.let { transformSlot(it, targetSlotId, transform) }
        )
        is MathNode.BigOperator -> node.copy(
            lower = transformSlot(node.lower, targetSlotId, transform),
            upper = transformSlot(node.upper, targetSlotId, transform),
            body = transformSlot(node.body, targetSlotId, transform)
        )
        is MathNode.Limit -> node.copy(
            variable = transformSlot(node.variable, targetSlotId, transform),
            target = transformSlot(node.target, targetSlotId, transform),
            body = transformSlot(node.body, targetSlotId, transform)
        )
        is MathNode.Delimited -> node.copy(
            body = transformSlot(node.body, targetSlotId, transform)
        )
        is MathNode.FuncApply -> node.copy(
            subscript = node.subscript?.let { transformSlot(it, targetSlotId, transform) },
            argument = transformSlot(node.argument, targetSlotId, transform)
        )
        is MathNode.Matrix -> node.copy(
            rows = node.rows.map { row ->
                row.map { cell -> transformSlot(cell, targetSlotId, transform) }
            }
        )
        is MathNode.PiecewiseCases -> node.copy(
            branches = node.branches.map { (expr, cond) ->
                transformSlot(expr, targetSlotId, transform) to transformSlot(cond, targetSlotId, transform)
            }
        )
        is MathNode.Accent -> node.copy(
            base = transformSlot(node.base, targetSlotId, transform)
        )
        is MathNode.ExtensibleArrow -> node.copy(
            above = transformSlot(node.above, targetSlotId, transform),
            below = node.below?.let { transformSlot(it, targetSlotId, transform) }
        )
    }

    fun insertNode(snapshot: MathEditorSnapshot, newNode: MathNode): MathEditorSnapshot {
        val currentSlot = findSlot(snapshot.root, snapshot.cursor.slotId) ?: snapshot.root
        val safeIdx = snapshot.cursor.index.coerceIn(0, currentSlot.nodes.size)
        val newRoot = transformSlot(snapshot.root, currentSlot.id) { slot ->
            val mutable = slot.nodes.toMutableList()
            mutable.add(safeIdx, newNode)
            slot.copy(nodes = mutable)
        }
        val childSlots = newNode.childSlots()
        val firstEmptyChild = childSlots.firstOrNull { it.nodes.isEmpty() } ?: childSlots.firstOrNull()
        val nextCursor = if (firstEmptyChild != null) {
            MathCursor(firstEmptyChild.id, firstEmptyChild.nodes.size)
        } else {
            MathCursor(currentSlot.id, safeIdx + 1)
        }
        return MathEditorSnapshot(newRoot, nextCursor)
    }

    fun insertSmartScript(
        snapshot: MathEditorSnapshot,
        withSup: Boolean,
        withSub: Boolean,
        presetSupNodes: List<MathNode>? = null
    ): MathEditorSnapshot {
        val currentSlot = findSlot(snapshot.root, snapshot.cursor.slotId) ?: snapshot.root
        val safeIdx = snapshot.cursor.index.coerceIn(0, currentSlot.nodes.size)
        val prevNode = if (safeIdx > 0) currentSlot.nodes[safeIdx - 1] else null

        val canWrapPrev = prevNode != null && !(prevNode is MathNode.Sym && (prevNode.kind == SymKind.OPERATOR || prevNode.kind == SymKind.RELATION))

        if (canWrapPrev) {
            if (prevNode is MathNode.Scripts) {
                val updatedSup = if (withSup) (prevNode.superscript ?: MathSlot(nodes = presetSupNodes ?: emptyList())) else prevNode.superscript
                val updatedSub = if (withSub) (prevNode.subscript ?: MathSlot()) else prevNode.subscript
                val upgraded = prevNode.copy(superscript = updatedSup, subscript = updatedSub)
                val newRoot = transformSlot(snapshot.root, currentSlot.id) { slot ->
                    val list = slot.nodes.toMutableList()
                    list[safeIdx - 1] = upgraded
                    slot.copy(nodes = list)
                }
                val targetSlot = when {
                    withSup && presetSupNodes == null -> upgraded.superscript!!
                    withSub -> upgraded.subscript!!
                    else -> currentSlot
                }
                val nextCursor = if (targetSlot.id == currentSlot.id) {
                    MathCursor(currentSlot.id, safeIdx)
                } else {
                    MathCursor(targetSlot.id, targetSlot.nodes.size)
                }
                return MathEditorSnapshot(newRoot, nextCursor)
            }

            val baseSlot = MathSlot(nodes = listOf(prevNode))
            val supSlot = if (withSup) MathSlot(nodes = presetSupNodes ?: emptyList()) else null
            val subSlot = if (withSub) MathSlot() else null
            val scriptNode = MathNode.Scripts(base = baseSlot, superscript = supSlot, subscript = subSlot)

            val newRoot = transformSlot(snapshot.root, currentSlot.id) { slot ->
                val list = slot.nodes.toMutableList()
                list[safeIdx - 1] = scriptNode
                slot.copy(nodes = list)
            }
            val nextCursor = when {
                presetSupNodes != null -> MathCursor(currentSlot.id, safeIdx)
                subSlot != null -> MathCursor(subSlot.id, 0)
                supSlot != null -> MathCursor(supSlot.id, 0)
                else -> MathCursor(currentSlot.id, safeIdx)
            }
            return MathEditorSnapshot(newRoot, nextCursor)
        } else {
            val baseSlot = MathSlot()
            val supSlot = if (withSup) MathSlot(nodes = presetSupNodes ?: emptyList()) else null
            val subSlot = if (withSub) MathSlot() else null
            val scriptNode = MathNode.Scripts(base = baseSlot, superscript = supSlot, subscript = subSlot)
            val newRoot = transformSlot(snapshot.root, currentSlot.id) { slot ->
                val list = slot.nodes.toMutableList()
                list.add(safeIdx, scriptNode)
                slot.copy(nodes = list)
            }
            return MathEditorSnapshot(newRoot, MathCursor(baseSlot.id, 0))
        }
    }

    fun insertSmartFraction(snapshot: MathEditorSnapshot, wrapPrecedingTerm: Boolean): MathEditorSnapshot {
        val currentSlot = findSlot(snapshot.root, snapshot.cursor.slotId) ?: snapshot.root
        val safeIdx = snapshot.cursor.index.coerceIn(0, currentSlot.nodes.size)
        if (!wrapPrecedingTerm || safeIdx == 0) {
            return insertNode(snapshot, MathNode.Fraction())
        }
        var start = safeIdx
        while (start > 0) {
            val candidate = currentSlot.nodes[start - 1]
            if (candidate is MathNode.Sym && (candidate.kind == SymKind.OPERATOR || candidate.kind == SymKind.RELATION)) {
                break
            }
            start--
        }
        if (start == safeIdx) {
            return insertNode(snapshot, MathNode.Fraction())
        }
        val numNodes = currentSlot.nodes.subList(start, safeIdx).toList()
        val denSlot = MathSlot()
        val frac = MathNode.Fraction(
            numerator = MathSlot(nodes = numNodes),
            denominator = denSlot
        )
        val newRoot = transformSlot(snapshot.root, currentSlot.id) { slot ->
            val list = slot.nodes.toMutableList()
            for (k in safeIdx - 1 downTo start) list.removeAt(k)
            list.add(start, frac)
            slot.copy(nodes = list)
        }
        return MathEditorSnapshot(newRoot, MathCursor(denSlot.id, 0))
    }

    fun moveRight(snapshot: MathEditorSnapshot): MathEditorSnapshot {
        val slot = findSlot(snapshot.root, snapshot.cursor.slotId) ?: return snapshot
        val idx = snapshot.cursor.index.coerceIn(0, slot.nodes.size)
        if (idx < slot.nodes.size) {
            val nextNode = slot.nodes[idx]
            val children = nextNode.childSlots()
            if (children.isNotEmpty()) {
                return MathEditorSnapshot(snapshot.root, MathCursor(children.first().id, 0))
            }
            return MathEditorSnapshot(snapshot.root, MathCursor(slot.id, idx + 1))
        }
        val parent = findParentInfo(snapshot.root, slot.id) ?: return snapshot
        return if (parent.childSlotIndex + 1 < parent.siblingSlots.size) {
            val nextSibling = parent.siblingSlots[parent.childSlotIndex + 1]
            MathEditorSnapshot(snapshot.root, MathCursor(nextSibling.id, 0))
        } else {
            MathEditorSnapshot(snapshot.root, MathCursor(parent.parentSlot.id, parent.parentNodeIndex + 1))
        }
    }

    fun moveLeft(snapshot: MathEditorSnapshot): MathEditorSnapshot {
        val slot = findSlot(snapshot.root, snapshot.cursor.slotId) ?: return snapshot
        val idx = snapshot.cursor.index.coerceIn(0, slot.nodes.size)
        if (idx > 0) {
            val prevNode = slot.nodes[idx - 1]
            val children = prevNode.childSlots()
            if (children.isNotEmpty()) {
                val lastChild = children.last()
                return MathEditorSnapshot(snapshot.root, MathCursor(lastChild.id, lastChild.nodes.size))
            }
            return MathEditorSnapshot(snapshot.root, MathCursor(slot.id, idx - 1))
        }
        val parent = findParentInfo(snapshot.root, slot.id) ?: return snapshot
        return if (parent.childSlotIndex > 0) {
            val prevSibling = parent.siblingSlots[parent.childSlotIndex - 1]
            MathEditorSnapshot(snapshot.root, MathCursor(prevSibling.id, prevSibling.nodes.size))
        } else {
            MathEditorSnapshot(snapshot.root, MathCursor(parent.parentSlot.id, parent.parentNodeIndex))
        }
    }

    fun jumpNextEmptySlot(snapshot: MathEditorSnapshot): MathEditorSnapshot {
        val allSlots = collectAllSlots(snapshot.root).filter { it.id != snapshot.root.id }
        if (allSlots.isEmpty()) return moveRight(snapshot)
        val curPos = allSlots.indexOfFirst { it.id == snapshot.cursor.slotId }
        val ordered = if (curPos >= 0) {
            allSlots.drop(curPos + 1) + allSlots.take(curPos + 1)
        } else {
            allSlots
        }
        val nextEmpty = ordered.firstOrNull { it.nodes.isEmpty() }
        return if (nextEmpty != null) {
            MathEditorSnapshot(snapshot.root, MathCursor(nextEmpty.id, 0))
        } else {
            moveRight(snapshot)
        }
    }

    fun deleteBackward(snapshot: MathEditorSnapshot): MathEditorSnapshot {
        val slot = findSlot(snapshot.root, snapshot.cursor.slotId) ?: return snapshot
        val idx = snapshot.cursor.index.coerceIn(0, slot.nodes.size)
        if (idx > 0) {
            val prevNode = slot.nodes[idx - 1]
            val children = prevNode.childSlots()
            if (children.isNotEmpty() && children.any { it.nodes.isNotEmpty() }) {
                val lastChild = children.last()
                return MathEditorSnapshot(snapshot.root, MathCursor(lastChild.id, lastChild.nodes.size))
            }
            val newRoot = transformSlot(snapshot.root, slot.id) { s ->
                val list = s.nodes.toMutableList()
                list.removeAt(idx - 1)
                s.copy(nodes = list)
            }
            return MathEditorSnapshot(newRoot, MathCursor(slot.id, idx - 1))
        }
        val parent = findParentInfo(snapshot.root, slot.id) ?: return snapshot
        if (parent.siblingSlots.all { it.nodes.isEmpty() }) {
            val newRoot = transformSlot(snapshot.root, parent.parentSlot.id) { ps ->
                val list = ps.nodes.toMutableList()
                list.removeAt(parent.parentNodeIndex)
                ps.copy(nodes = list)
            }
            return MathEditorSnapshot(newRoot, MathCursor(parent.parentSlot.id, parent.parentNodeIndex))
        }
        if (parent.parentNode is MathNode.Scripts &&
            slot.id != parent.parentNode.base.id &&
            (parent.parentNode.superscript?.nodes?.isEmpty() != false) &&
            (parent.parentNode.subscript?.nodes?.isEmpty() != false)
        ) {
            val baseNodes = parent.parentNode.base.nodes
            val newRoot = transformSlot(snapshot.root, parent.parentSlot.id) { ps ->
                val list = ps.nodes.toMutableList()
                list.removeAt(parent.parentNodeIndex)
                list.addAll(parent.parentNodeIndex, baseNodes)
                ps.copy(nodes = list)
            }
            return MathEditorSnapshot(
                newRoot,
                MathCursor(parent.parentSlot.id, parent.parentNodeIndex + baseNodes.size)
            )
        }
        return moveLeft(snapshot)
    }

    fun findEnclosingMatrixOrCases(root: MathSlot, cursorSlotId: String): ParentInfo? {
        var curId: String? = cursorSlotId
        while (curId != null) {
            val info = findParentInfo(root, curId) ?: return null
            if (info.parentNode is MathNode.Matrix || info.parentNode is MathNode.PiecewiseCases) {
                return info
            }
            curId = info.parentSlot.id
        }
        return null
    }

    fun modifyEnclosingStructure(
        snapshot: MathEditorSnapshot,
        action: StructureEditAction
    ): MathEditorSnapshot {
        val info = findEnclosingMatrixOrCases(snapshot.root, snapshot.cursor.slotId) ?: return snapshot
        var nextSlotId = snapshot.cursor.slotId

        val replacedNode: MathNode = when (val n = info.parentNode) {
            is MathNode.Matrix -> {
                if (n.bracket == MatrixBracket.BINOM) return snapshot
                val rowCount = n.rows.size
                val colCount = n.rows.firstOrNull()?.size ?: 1
                when (action) {
                    StructureEditAction.ADD_ROW -> {
                        val newRow = List(colCount) { MathSlot() }
                        nextSlotId = newRow.first().id
                        n.copy(rows = n.rows + listOf(newRow))
                    }
                    StructureEditAction.REMOVE_ROW -> {
                        if (rowCount <= 1) return snapshot
                        val trimmed = n.rows.dropLast(1)
                        nextSlotId = trimmed.last().first().id
                        n.copy(rows = trimmed)
                    }
                    StructureEditAction.ADD_COL -> {
                        val updated = n.rows.map { it + MathSlot() }
                        nextSlotId = updated.first().last().id
                        n.copy(rows = updated)
                    }
                    StructureEditAction.REMOVE_COL -> {
                        if (colCount <= 1) return snapshot
                        val trimmed = n.rows.map { it.dropLast(1) }
                        nextSlotId = trimmed.first().last().id
                        n.copy(rows = trimmed)
                    }
                }
            }
            is MathNode.PiecewiseCases -> {
                when (action) {
                    StructureEditAction.ADD_ROW -> {
                        val expr = MathSlot()
                        val cond = MathSlot()
                        nextSlotId = expr.id
                        n.copy(branches = n.branches + (expr to cond))
                    }
                    StructureEditAction.REMOVE_ROW -> {
                        if (n.branches.size <= 1) return snapshot
                        val trimmed = n.branches.dropLast(1)
                        nextSlotId = trimmed.last().first.id
                        n.copy(branches = trimmed)
                    }
                    else -> return snapshot
                }
            }
            else -> return snapshot
        }

        val newRoot = transformSlot(snapshot.root, info.parentSlot.id) { ps ->
            val list = ps.nodes.toMutableList()
            list[info.parentNodeIndex] = replacedNode
            ps.copy(nodes = list)
        }
        val targetSlot = findSlot(newRoot, nextSlotId) ?: newRoot
        return MathEditorSnapshot(newRoot, MathCursor(targetSlot.id, targetSlot.nodes.size))
    }
}

enum class StructureEditAction {
    ADD_ROW,
    REMOVE_ROW,
    ADD_COL,
    REMOVE_COL
}
