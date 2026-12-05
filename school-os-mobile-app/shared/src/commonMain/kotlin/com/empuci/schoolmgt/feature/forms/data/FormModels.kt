package com.empuci.schoolmgt.feature.forms.data
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable data class FormSummaryDto(val id:String?=null,val title:String?=null,val description:String?=null,val status:String?=null,val scope:String?=null,val updatedAt:String?=null,val publishedAt:String?=null)
@Serializable data class FieldDto(val id:String?=null,val key:String?=null,val label:String?=null,val fieldType:String?=null,val required:Boolean?=null,val placeholder:String?=null,val options:List<String>?=null,val active:Boolean?=null,val position:Int?=null)
@Serializable data class FormDetailDto(val id:String?=null,val title:String?=null,val description:String?=null,val status:String?=null,val scope:String?=null,val fields:List<FieldDto> = emptyList())
@Serializable data class SubmissionDto(val id:String?=null,val formId:String?=null,val submittedBy:String?=null,val submittedAt:String?=null,val answers:Map<String, JsonElement>?=null)
@Serializable data class SubmissionRequest(val answers: Map<String, JsonElement>)
@Serializable data class CreateFormRequest(val title:String, val description:String?=null, val scope:String?=null)
@Serializable data class UpdateFormRequest(val title:String?=null, val description:String?=null)
@Serializable data class CreateFieldRequest(val key:String, val label:String, val fieldType:String, val required:Boolean=false, val placeholder:String?=null, val options:List<String>?=null)
@Serializable data class UpdateFieldRequest(val label:String?=null, val fieldType:String?=null, val required:Boolean?=null, val placeholder:String?=null, val options:List<String>?=null)
@Serializable data class FieldOrderRequest(val fieldIds:List<String>)
@Serializable data class CustomFieldDto(val id:String?=null,val key:String?=null,val label:String?=null,val fieldType:String?=null,val required:Boolean?=null,val active:Boolean?=null,val options:List<String>?=null)
