package com.example

import com.example.data.db.PyqQuestionEntity
import com.example.ui.screens.PyqNature
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * સ્થિર / મિક્સ વર્ગીકરણ: યુઝરની સમજ મુજબ સિદ્ધાંત/તથ્ય આધારિત પ્રશ્ન "સ્થિર" અને કરંટ-લિંક્ડ
 * પ્રશ્ન "મિક્સ". જ્યાં સંકેત સ્પષ્ટ ન હોય ત્યાં પ્રશ્ન અનિશ્ચિત રહેવો જોઈએ — એ જ શરત છે જે
 * કોષ્ટકને ખોટો આંકડો બતાવતું અટકાવે છે.
 */
class PyqNatureTest {

    private fun question(
        text: String,
        sourceBook: String = "",
        sourcePdfName: String = "",
        topicName: String = ""
    ) = PyqQuestionEntity(
        questionText = text,
        optionA = "A",
        optionB = "B",
        optionC = "C",
        optionD = "D",
        sourceBook = sourceBook,
        sourcePdfName = sourcePdfName,
        topicName = topicName,
        contentHash = "hash-${text.hashCode()}"
    )

    @Test
    fun conceptQuestionsAreStatic() {
        assertEquals(
            PyqNature.STATIC,
            PyqNature.classify(
                question("ભારતીય બંધારણની કલમ 21 હેઠળ કયો મૂળભૂત અધિકાર આવે છે?")
            )
        )
        assertEquals(
            PyqNature.STATIC,
            PyqNature.classify(question("Which article of the Constitution deals with the right to life?"))
        )
        assertEquals(
            PyqNature.STATIC,
            PyqNature.classify(question("પૃથ્વીની આંતરિક સંરચના કેવી રીતે રચાયેલી છે?"))
        )
        // સ્રોત જ સ્ટાન્ડર્ડ રેફરન્સ હોય તો સ્થિર તરફ વધુ વજન.
        assertEquals(
            PyqNature.STATIC,
            PyqNature.classify(question("વાતાવરણનું તાપમાન વિતરણ", sourceBook = "NCERT Class 11"))
        )
    }

    @Test
    fun currentLinkedQuestionsAreMix() {
        assertEquals(
            PyqNature.MIX,
            PyqNature.classify(
                question("તાજેતરમાં સરકારે જાહેર કરેલી નવી યોજના હેઠળ કયા લાભ મળે છે?")
            )
        )
        // કરંટ-અફેર્સ શબ્દો (recently/launched/mission) → મિક્સ.
        assertEquals(
            PyqNature.MIX,
            PyqNature.classify(question("Recently launched mission aims to improve which sector?"))
        )
        assertEquals(
            PyqNature.MIX,
            PyqNature.classify(question("રાજ્યમાં રાષ્ટ્રપતિ શાસન પર ચર્ચા", sourceBook = "Vision IAS Current Affairs"))
        )
    }

    @Test
    fun unclearQuestionsStayUnknown() {
        // કોઈ સંકેત નથી → અનિશ્ચિત (સ્થિર/મિક્સ કોઈ આંકડામાં નહીં).
        assertEquals(PyqNature.UNKNOWN, PyqNature.classify(question("નીચેનામાંથી કયું વિધાન સાચું છે?")))
        // બંને તરફ સંકેત છે પણ ફરક નાનો છે → અનિશ્ચિત જ રહે.
        assertEquals(
            PyqNature.UNKNOWN,
            PyqNature.classify(question("વર્તમાન બંધારણની કલમ કઈ છે?"))
        )
        // વર્ષ-ઉલ્લેખ (2014 પછી) એ ઘટના-લિંક્ડ સંકેત છે.
        assertEquals(
            PyqNature.MIX,
            PyqNature.classify(question("2024 માં યોજાયેલી પરિષદમાં કયો નિર્ણય લેવાયો?"))
        )
    }

    @Test
    fun labelsAreGujaratiAndUnknownIsTheEmptyValue() {
        assertEquals("સ્થિર", PyqNature.label(PyqNature.STATIC))
        assertEquals("મિક્સ", PyqNature.label(PyqNature.MIX))
        assertEquals("અનિશ્ચિત", PyqNature.label(PyqNature.UNKNOWN))
        // અનિશ્ચિત એ ખાલી મૂલ્ય છે, એટલે DB માં જૂની હરોળ ખાલી જ રહે (કંઈ ધારી ન લેવાય).
        assertEquals("", PyqNature.UNKNOWN)
    }
}
