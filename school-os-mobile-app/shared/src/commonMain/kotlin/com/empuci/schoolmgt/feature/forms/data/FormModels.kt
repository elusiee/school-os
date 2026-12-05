package com.empuci.schoolmgt.feature.forms.data
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable data class FormSummaryDto(val id:String?=null,val title:String?=null,val description:String?=null,val status:String?=null,val scope:String?=null,val updatedAt:String?=null,val publishedAt:String?=null)
@Serializable data class FieldDto(val id:String?=null,val fieldKey:String?=null,val label:String?=null,val type:String?=null,val helpText:String?=null,val required:Boolean?=null,val sensitive:Boolean?=null,val active:Boolean?=null,val options:List<String>?=null,val sortOrder:Int?=null)
@Serializable data class FormDetailDto(val id:String?=null,val title:String?=null,val description:String?=null,val status:String?=null,val scope:String?=null,val fields:List<FieldDto> = emptyList())
@Serializable data class SubmissionDto(val id:String?=null,val formId:String?=null,val submittedBy:String?=null,val submittedAt:String?=null,val answers:Map<String, JsonElement>?=null)
@Serializable data class SubmissionRequest(val answers: Map<String, JsonElement>)
@Serializable data class CreateFormRequest(val title:String, val description:String?=null, val allowMultipleSubmissions:Boolean?=null, val fields:List<CreateFieldRequest>?=null)
@Serializable data class UpdateFormRequest(val title:String?=null, val description:String?=null)
@Serializable data class CreateFieldRequest(val fieldKey:String, val label:String, val type:String, val required:Boolean=false, val sensitive:Boolean=false, val helpText:String?=null, val options:List<String>?=null)
@Serializable data class UpdateFieldRequest(val label:String?=null, val helpText:String?=null, val required:Boolean?=null, val sensitive:Boolean?=null, val options:List<String>?=null)
@Serializable data class FieldOrderRequest(val fieldIds:List<String>)
@Serializable data class CustomFieldDto(val id:String?=null,val key:String?=null,val fieldKey:String?=null,val label:String?=null,val fieldType:String?=null,val type:String?=null,val required:Boolean?=null,val active:Boolean?=null,val options:List<String>?=null)
