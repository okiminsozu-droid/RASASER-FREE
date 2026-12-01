package com.rasaser.free.tinimax

/** Engine-independent queue; shuffle never loses the original ordering. */
class PlaybackQueue<T:Any>(private val random: kotlin.random.Random = kotlin.random.Random.Default) {
    enum class Repeat { OFF, ALL, ONE }
    private var original = emptyList<T>()
    private var order = emptyList<T>()
    private var index = -1
    var repeat = Repeat.OFF
    var shuffled = false
        private set
    val current: T? get() = order.getOrNull(index)
    fun replace(items: List<T>, selected: T) {
        original = (items + selected).distinct()
        order = if (shuffled) listOf(selected) + original.filter { it != selected }.shuffled(random) else original
        index = order.indexOf(selected)
    }
    fun replaceReference(old:T,new:T?){
        val selected=current
        val oldIndex=index
        fun remap(list:List<T>):List<T> = list.mapNotNull{if(it==old)new else it}.distinct()
        original=remap(original)
        order=remap(order)
        val replacement=if(selected==old)new else selected
        index=if(replacement!=null)order.indexOf(replacement) else (oldIndex-1).coerceIn(-1,order.lastIndex)
    }
    fun toggleShuffle() {
        val selected = current
        shuffled = !shuffled
        order = if (shuffled && selected != null) listOf(selected) + original.filter { it != selected }.shuffled(random) else original
        index = if (selected == null) -1 else order.indexOf(selected)
    }
    fun cycleRepeat() { repeat = Repeat.entries[(repeat.ordinal + 1) % Repeat.entries.size] }
    fun next(automatic: Boolean = false): T? {
        if (order.isEmpty()) return null
        if (automatic && repeat == Repeat.ONE) return current
        if (index + 1 < order.size) index++
        else if (repeat == Repeat.ALL) index = 0
        else return null
        return current
    }
    fun previous(): T? {
        if (index > 0) index--
        else if (repeat == Repeat.ALL && order.isNotEmpty()) index = order.lastIndex
        else return null
        return current
    }
}
