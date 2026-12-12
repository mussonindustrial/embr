package com.mussonindustrial.embr.common.expressions

import com.inductiveautomation.ignition.common.expressions.ExpressionFunctionManager
import com.inductiveautomation.ignition.common.expressions.functions.Function
import com.mussonindustrial.embr.common.IgnitionScope

fun ExpressionFunctionManager.addFunction(
    descriptor: ExpressionFunction,
    function: Function,
    scope: IgnitionScope,
) {
    require(scope in descriptor.scopes) {
        "${descriptor.name} is not available in the $scope scope"
    }
    require(descriptor.function.isInstance(function)) {
        "${function::class.qualifiedName} does not provide ${descriptor.function.qualifiedName}"
    }

    descriptor.docs.register(descriptor.function)
    this.categories.add(descriptor.category)
    this.addFunction(descriptor.name, descriptor.category, function)
}
