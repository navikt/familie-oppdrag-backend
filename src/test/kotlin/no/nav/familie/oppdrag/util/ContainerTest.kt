package no.nav.familie.oppdrag.util

import org.springframework.boot.test.util.TestPropertyValues
import org.springframework.context.ApplicationContextInitializer
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.annotation.ComponentScan
import org.springframework.context.annotation.Configuration
import org.testcontainers.containers.GenericContainer
import org.testcontainers.images.builder.Transferable

@Configuration
@ComponentScan("no.nav.familie.oppdrag")
class TestConfig

fun <T : GenericContainer<T>> T.medMqmAutoritet(): T =
    withCopyToContainer(
        Transferable.of(
            """
            SET AUTHREC PRINCIPAL('mqm') OBJTYPE(QMGR) AUTHADD(ALL)
            SET AUTHREC PROFILE('**') PRINCIPAL('mqm') OBJTYPE(QUEUE) AUTHADD(ALL)
            """.trimIndent(),
        ),
        "/etc/mqm/99-mqm-autoritet.mqsc",
    )

object Containers {
    var ibmMQContainer =
        MyGeneralContainer("ibmcom/mq")
            .withEnv("LICENSE", "accept")
            .withEnv("MQ_QMGR_NAME", "QM1")
            .withEnv("persistance.enabled", "true")
            .medMqmAutoritet()
            .withExposedPorts(1414)

    class MyGeneralContainer(
        imageName: String,
    ) : GenericContainer<MyGeneralContainer>(imageName)

    class MQInitializer : ApplicationContextInitializer<ConfigurableApplicationContext> {
        override fun initialize(configurableApplicationContext: ConfigurableApplicationContext) {
            TestPropertyValues
                .of(
                    "oppdrag.mq.port=" + ibmMQContainer.getMappedPort(1414),
                    "oppdrag.mq.queuemanager=QM1",
                    "oppdrag.mq.send=DEV.QUEUE.1",
                    "oppdrag.mq.mottak=DEV.QUEUE.1",
                    "oppdrag.mq.channel=DEV.ADMIN.SVRCONN",
                    "oppdrag.mq.hostname=localhost",
                    "oppdrag.mq.user=admin",
                    "oppdrag.mq.password: passw0rd",
                    "oppdrag.mq.enabled: true",
                    "oppdrag.mq.mottak.enabled: true",
                ).applyTo(configurableApplicationContext.environment)
        }
    }
}
