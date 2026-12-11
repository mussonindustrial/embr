package com.mussonindustrial.embr.snmp.mibs

class MibLinker {

    private val strings = MibStringPool()
    private val rows = MibRows(strings)
    private val modules = ArrayList<MibModule>()
    private val problems = ArrayList<MibProblem>()

    fun add(parsed: MibParser.Result) {
        parsed.modules.forEach { module ->
            val index = modules.size
            modules += module.copy(values = emptyList())
            module.values.forEach { value ->
                if (!rows.add(index, value)) {
                    problems +=
                        MibProblem(
                            module.source,
                            value.line,
                            "${module.name}: '${value.name}' has an OID value without a number.",
                        )
                }
            }
        }
        if (parsed.modules.isEmpty()) problems += parsed.problems
    }

    fun addProblem(problem: MibProblem) {
        problems += problem
    }

    fun link(): MibLink = MibLink(strings, rows, modules, problems)
}
