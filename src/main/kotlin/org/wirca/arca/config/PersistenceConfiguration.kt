/*
 * Copyright (C) 2011 - 2013 by Eero Laukkanen, Risto Virtanen, Jussi Patana,
 * Juha Viljanen, Joona Koistinen, Pekka Rihtniemi, Mika Kekäle, Roope Hovi,
 * Mikko Valjus, Timo Lehtinen, Jaakko Harjuhahto, Jonne Viitanen, Jari Jaanto,
 * Toni Sevenius, Anssi Matti Helin, Jerome Saarinen, Markus Kere
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package org.wirca.arca.config

import jakarta.persistence.EntityManagerFactory
import org.flywaydb.core.Flyway
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.DependsOn
import org.springframework.context.annotation.Primary
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.orm.jpa.JpaTransactionManager
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter
import org.springframework.transaction.PlatformTransactionManager
import javax.sql.DataSource

@Configuration
@EnableJpaRepositories(
    basePackages = ["org.wirca.arca.user"],
    entityManagerFactoryRef = "userEntityManagerFactory",
    transactionManagerRef = "userTransactionManager",
)
class PersistenceConfiguration {

    @Bean
    @ConfigurationProperties(prefix = "spring.datasource.maindb")
    fun mainDbDataSourceProperties(): DataSourceProperties = DataSourceProperties()

    @Primary
    @Bean(name = ["mainDbDataSource"])
    fun mainDbDataSource(): DataSource =
        mainDbDataSourceProperties().initializeDataSourceBuilder().build()

    @Bean
    fun mainDbJdbcTemplate(
        @Qualifier("mainDbDataSource") dataSource: DataSource
    ): JdbcTemplate =
        JdbcTemplate(dataSource)

    @Bean(initMethod = "migrate")
    fun mainDbFlyway(
        @Qualifier("mainDbDataSource") dataSource: DataSource,
        @Value("\${arca.migrations.maindb}") locations: Array<String>,
    ): Flyway = flyway(dataSource, locations)

    @Primary
    @DependsOn("mainDbFlyway")
    @Bean(name = ["mainDbEntityManagerFactory"])
    fun mainDbEntityManagerFactory(
        @Qualifier("mainDbDataSource") dataSource: DataSource,
    ): LocalContainerEntityManagerFactoryBean {
        return LocalContainerEntityManagerFactoryBean().apply {
            this.dataSource = dataSource
            setPackagesToScan("org.wirca.arca.rcacase", "org.wirca.arca.cause", "org.wirca.arca.classification")
            jpaVendorAdapter = HibernateJpaVendorAdapter().apply {
                setGenerateDdl(false)
            }
            setJpaPropertyMap(
                mapOf(
                    "hibernate.hbm2ddl.auto" to "none",
                    "hibernate.format_sql" to "true",
                    "hibernate.physical_naming_strategy" to
                        "org.hibernate.boot.model.naming.PhysicalNamingStrategyStandardImpl",
                )
            )
        }
    }

    @Primary
    @Bean(name = ["mainDbTransactionManager"])
    fun mainDbTransactionManager(
        @Qualifier("mainDbEntityManagerFactory") entityManagerFactory: EntityManagerFactory,
    ): PlatformTransactionManager = JpaTransactionManager(entityManagerFactory)

    @Bean
    @ConfigurationProperties(prefix = "spring.datasource.userdb")
    fun userDbDataSourceProperties(): DataSourceProperties = DataSourceProperties()

    @Bean(name = ["userDbDataSource"])
    fun userDbDataSource(): DataSource =
        userDbDataSourceProperties().initializeDataSourceBuilder().build()

    @Bean
    fun userDbJdbcTemplate(
        @Qualifier("userDbDataSource") dataSource: DataSource
    ): JdbcTemplate =
        JdbcTemplate(dataSource)

    @Bean(initMethod = "migrate")
    fun userDbFlyway(
        @Qualifier("userDbDataSource") dataSource: DataSource,
        @Value("\${arca.migrations.userdb}") locations: Array<String>,
    ): Flyway = flyway(dataSource, locations)

    @DependsOn("userDbFlyway")
    @Bean(name = ["userEntityManagerFactory"])
    fun userEntityManagerFactory(
        @Qualifier("userDbDataSource") dataSource: DataSource,
    ): LocalContainerEntityManagerFactoryBean {
        return LocalContainerEntityManagerFactoryBean().apply {
            this.dataSource = dataSource
            setPackagesToScan("org.wirca.arca.user")
            jpaVendorAdapter = HibernateJpaVendorAdapter().apply {
                setGenerateDdl(false)
            }
            setJpaPropertyMap(
                mapOf(
                    "hibernate.hbm2ddl.auto" to "none",
                    "hibernate.format_sql" to "true",
                    "hibernate.physical_naming_strategy" to
                        "org.hibernate.boot.model.naming.PhysicalNamingStrategyStandardImpl",
                )
            )
        }
    }

    @Bean(name = ["userTransactionManager"])
    fun userTransactionManager(
        @Qualifier("userEntityManagerFactory") entityManagerFactory: EntityManagerFactory,
    ): PlatformTransactionManager = JpaTransactionManager(entityManagerFactory)

    /** Databases created before Flyway was taken into use already have the tables of version 1. */
    private fun flyway(dataSource: DataSource, locations: Array<String>): Flyway =
        Flyway.configure()
            .dataSource(dataSource)
            .locations(*locations)
            .baselineOnMigrate(true)
            .baselineVersion("1")
            .load()
}
