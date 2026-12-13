with open('RoleProvisioningService.java','r',encoding='utf-8') as f:
    for i,line in enumerate(f):
        if i>=18 and i<35:
            print(i+1, repr(line))
