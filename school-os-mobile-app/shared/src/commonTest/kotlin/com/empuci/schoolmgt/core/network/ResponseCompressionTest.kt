package com.empuci.schoolmgt.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.coroutines.runBlocking
import kotlin.test.*

class ResponseCompressionTest {
 private val original="""{"message":"compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response compressed response "}"""
 private val gzip=byteArrayOf(31,-117,8,0,0,0,0,0,2,3,-19,-56,-79,9,0,32,12,0,-63,85,66,-58,112,27,-47,96,-91,6,83,-118,-69,-21,24,22,95,61,127,91,-69,69,-28,102,-102,-76,-52,-18,-21,-99,85,121,-15,57,-62,4,-61,48,12,-61,48,12,-61,-80,-65,76,-49,5,98,-115,-111,54,-58,11,0,0)
 @Test fun gzipAndUncompressedResponses()=runBlocking {
  for(encoding in listOf("gzip","identity")) {
   val engine=MockEngine { request ->
    val accepted=request.headers[HttpHeaders.AcceptEncoding].orEmpty()
    assertTrue(accepted.contains("gzip"));assertFalse(accepted.contains("deflate"))
    assertNull(request.headers[HttpHeaders.ContentEncoding])
    respond(if(encoding=="gzip")gzip else original.encodeToByteArray(),HttpStatusCode.OK,if(encoding=="identity")Headers.Empty else headersOf(HttpHeaders.ContentEncoding,encoding))
   }
   val client=HttpClient(engine){installSchoolResponseCompression()}
   try{assertEquals(original,client.get("https://test.invalid/response").bodyAsText())}finally{client.close()}
  }
 }
 @Test fun compressedErrorsRemainReadable()=runBlocking {
  val engine=MockEngine{respond(gzip,HttpStatusCode.BadRequest,headersOf(HttpHeaders.ContentEncoding,"gzip"))}
  val client=HttpClient(engine){installSchoolResponseCompression()}
  try{val response=client.get("https://test.invalid/error");assertEquals(400,response.status.value);assertEquals(original,response.bodyAsText())}finally{client.close()}
 }
}
