package app.iris.capabilities.calculator

import app.iris.capabilities.Capability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** The capabilities of the core's module `calculator`. */
@Module
@InstallIn(SingletonComponent::class)
internal interface CalculatorBindings {
    @Binds @IntoSet fun compute(capability: CalculatorCompute): Capability
}
