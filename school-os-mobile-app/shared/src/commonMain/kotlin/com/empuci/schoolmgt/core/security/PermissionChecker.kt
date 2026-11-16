package com.empuci.schoolmgt.core.security

import com.empuci.schoolmgt.feature.auth.data.model.UserDto

class PermissionChecker {


    fun can(
        user:UserDto,
        permission:String
    ):Boolean{


        return user.assignments.any {


            it.permissions.contains(permission)

        }

    }

}