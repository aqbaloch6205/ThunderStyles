package com.thunder.lock.domain.model

data class Composition(
    val items: List<CompositionItem> = listOf(CompositionItem(id = 0, clock = true)),
    val nextId: Int = 1,
    val behindDepth: Set<Int>? = null
) {
    val clockItem: CompositionItem?
        get() = items.firstOrNull { it.clock }

    val widgetStyles: Set<Int>
        get() = items.filterNot { it.clock }.mapTo(LinkedHashSet()) { it.style }

    fun item(id: Int): CompositionItem? = items.firstOrNull { it.id == id }

    fun withClock(): Composition = if (clockItem != null) this else copy(items = items + CompositionItem(id = nextId, clock = true), nextId = nextId + 1)

    fun add(style: Int, large: FacePlacement?, small: FacePlacement?): Composition =
        copy(items = items + CompositionItem(id = nextId, style = style, large = large, small = small, smallLinked = true), nextId = nextId + 1)

    fun remove(id: Int): Composition = kept(items.filterNot { it.id == id })

    fun removeStyle(style: Int): Composition = kept(items.filterNot { !it.clock && it.style == style })

    fun place(id: Int, state: ItemState, placement: FacePlacement): Composition =
        copy(items = items.map { if (it.id == id) it.with(state, placement) else it })

    fun move(id: Int, steps: Int): Composition {
        val from = items.indexOfFirst { it.id == id }
        if (from < 0) return this
        val to = (from + steps).coerceIn(0, items.lastIndex)
        if (to == from) return this
        val moved = items.toMutableList().apply { add(to, removeAt(from)) }
        val behind = behindDepth ?: return copy(items = moved)
        return copy(items = moved, behindDepth = moved.take(behind.size).mapTo(LinkedHashSet()) { it.id })
    }

    fun depthOrdered(widgetsFront: Boolean): Composition = when {
        behindDepth != null -> this
        widgetsFront -> {
            val clock = clockItem
            copy(items = listOfNotNull(clock) + items.filterNot { it === clock }, behindDepth = setOfNotNull(clock?.id))
        }

        else -> copy(behindDepth = items.mapTo(LinkedHashSet()) { it.id })
    }

    fun depthPosition(id: Int): OrderPosition? {
        val order = depthOrder() ?: return null
        val index = order.indexOf(id)
        return if (index < 0) null else OrderPosition(index, order.size)
    }

    fun moveAroundDepth(id: Int, steps: Int): Composition {
        val order = depthOrder()?.toMutableList() ?: return move(id, steps)
        val from = order.indexOf(id)
        if (from < 0) return this
        val to = (from + steps).coerceIn(0, order.lastIndex)
        if (to == from) return this
        order.add(to, order.removeAt(from))
        val byId = items.associateBy { it.id }
        val subject = order.indexOf(null)
        return copy(items = order.mapNotNull { it?.let(byId::get) }, behindDepth = order.take(subject).filterNotNullTo(LinkedHashSet()))
    }

    private fun depthOrder(): List<Int?>? {
        val behind = behindDepth ?: return null
        val (back, front) = items.partition { it.id in behind }
        return back.map { it.id } + null + front.map { it.id }
    }

    private fun kept(next: List<CompositionItem>, joined: Set<Int> = emptySet()): Composition {
        val behind = behindDepth ?: return copy(items = next)
        return copy(items = next, behindDepth = next.filter { it.id in behind || it.id in joined }.mapTo(LinkedHashSet()) { it.id })
    }

    fun group(ids: List<Int>, style: Int): Composition {
        val index = items.indexOfFirst { it.id in ids }
        if (index < 0) return this
        val linked = items.filter { it.id in ids }.all { it.followsLarge }
        val rest = items.filterNot { it.id in ids }.toMutableList()
        rest.add(index.coerceAtMost(rest.size), CompositionItem(id = nextId, style = style, smallLinked = linked))
        val joined = if (behindDepth?.contains(items[index].id) == true) setOf(nextId) else emptySet()
        return kept(rest, joined).copy(nextId = nextId + 1)
    }

    fun ungroup(id: Int, members: List<UngroupedItem>): Composition {
        val index = items.indexOfFirst { it.id == id }
        if (index < 0) return this
        val linked = items[index].followsLarge
        val created = members.mapIndexed { offset, member ->
            CompositionItem(
                id = nextId + offset,
                style = member.style,
                large = member.large,
                small = member.small,
                aodLarge = member.aodLarge?.takeIf { it != member.large },
                aodSmall = member.aodSmall?.takeIf { it != member.small },
                hidden = member.hidden,
                smallLinked = linked
            )
        }
        val next = items.toMutableList().apply {
            removeAt(index)
            addAll(index, created)
        }
        val joined = if (behindDepth?.contains(id) == true) created.mapTo(HashSet()) { it.id } else emptySet()
        return kept(next, joined).copy(nextId = nextId + members.size)
    }

    fun retain(available: Set<Int>): Composition = kept(items.filter { it.clock || it.style in available })
}
