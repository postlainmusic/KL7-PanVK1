package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PortableMigrationTest {
    data class Record(val namespace: String, val version: Int, val text: String)
    @Test fun migrationIsPureAndOrdered() {
        val m=PortableMigrations("theme",Record::namespace,Record::version)
        m.add(1){it.copy(version=2,text=it.text+"a")}
        m.add(2){it.copy(version=3,text=it.text+"b")}
        assertEquals("ab",m.migrate(Record("theme",1,""),3).text)
        assertFailsWith<IllegalStateException>{m.migrate(Record("theme",1,""),4)}
        assertFailsWith<IllegalArgumentException>{m.migrate(Record("theme",2,""),1)}
        assertFailsWith<IllegalArgumentException>{m.add(1){it}}
    }
    @Test fun rejectsWrongNamespaceAndStep() {
        val m=PortableMigrations("theme",Record::namespace,Record::version)
        m.add(1){it.copy(version=3)}
        assertFailsWith<IllegalStateException>{m.migrate(Record("theme",1,""),2)}
        assertFailsWith<IllegalArgumentException>{m.migrate(Record("other",1,""),2)}
    }
}
