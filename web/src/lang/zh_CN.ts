export default {
  // 路由国际化
  route: {
    dashboard: '首页',
    document: '项目文档'
  },
  // 登录页面国际化
  login: {
    tenant: '租户',
    welcome: '欢迎登录',
    subtitle: '登录账号继续管理你的平台',
    tagline: '登录账号继续使用神秘访客管理系统',
    refresh: '刷新',
    or: '或',
    openFromWorkbench: '请从工作台打开',
    failed: '登录失败',
    captchaLoadFailed: '验证码加载失败，请重试',
    selectPlaceholder: '请选择/输入公司名称',
    username: '用户名',
    password: '密码',
    login: '登 录',
    logging: '登 录 中...',
    code: '验证码',
    rememberPassword: '记住我',
    switchRegisterPage: '立即注册',
    rule: {
      tenantId: {
        required: '请输入您的租户编号'
      },
      username: {
        required: '请输入您的账号'
      },
      password: {
        required: '请输入您的密码'
      },
      code: {
        required: '请输入验证码'
      }
    },
    social: {
      wechat: '微信登录',
      maxkey: 'MaxKey登录',
      topiam: 'TopIam登录',
      gitee: 'Gitee登录',
      github: 'Github登录'
    }
  },
  // 注册页面国际化
  register: {
    selectPlaceholder: '请选择/输入公司名称',
    username: '用户名',
    password: '密码',
    confirmPassword: '确认密码',
    register: '注 册',
    registering: '注 册 中...',
    registerSuccess: '恭喜你，您的账号 {username} 注册成功！',
    code: '验证码',
    switchLoginPage: '使用已有账户登录',
    rule: {
      tenantId: {
        required: '请输入您的租户编号'
      },
      username: {
        required: '请输入您的账号',
        length: '用户账号长度必须介于 {min} 和 {max} 之间'
      },
      password: {
        required: '请输入您的密码',
        length: '用户密码长度必须介于 {min} 和 {max} 之间',
        pattern: '不能包含非法字符：{strings}'
      },
      code: {
        required: '请输入验证码'
      },
      confirmPassword: {
        required: '请再次输入您的密码',
        equalToPassword: '两次输入的密码不一致'
      }
    }
  },
  // 个人信息页面国际化
  profile: {
    personalInfo: '个人信息',
    basicInfo: '基本资料',
    username: '用户名称',
    phoneNumber: '手机号码',
    email: '用户邮箱',
    department: '所属部门',
    role: '所属角色',
    createTime: '创建日期',
    tabs: {
      userInfo: '基本资料',
      resetPassword: '修改密码',
      thirdParty: '第三方应用',
      onlineDevice: '在线设备'
    },
    userInfo: {
      nickname: '用户昵称',
      phoneNumber: '手机号码',
      email: '邮箱',
      gender: '性别',
      male: '男',
      female: '女',
      unknown: '未知',
      save: '保存',
      close: '关闭',
      validation: {
        nickNameRequired: '用户昵称不能为空',
        emailRequired: '邮箱地址不能为空',
        emailFormat: '请输入正确的邮箱地址',
        phoneRequired: '手机号码不能为空',
        phoneFormat: '请输入正确的手机号码'
      },
      updateSuccess: '修改成功'
    },
    resetPassword: {
      oldPassword: '旧密码',
      newPassword: '新密码',
      confirmPassword: '确认密码',
      oldPasswordPlaceholder: '请输入旧密码',
      newPasswordPlaceholder: '请输入新密码',
      confirmPasswordPlaceholder: '请确认新密码',
      submit: '保存',
      reset: '关闭',
      validation: {
        oldPasswordRequired: '旧密码不能为空',
        newPasswordRequired: '新密码不能为空',
        confirmPasswordRequired: '确认密码不能为空',
        passwordLength: '长度在 6 到 20 个字符',
        passwordPattern: '不能包含非法字符：< > " \' \\ |',
        passwordMismatch: '两次输入的密码不一致'
      }
    },
    thirdParty: {
      serialNumber: '序号',
      platform: '绑定账号平台',
      avatar: '头像',
      systemAccount: '系统账号',
      bindTime: '绑定时间',
      operation: '操作',
      unbind: '解绑',
      bindDescription: '你可以绑定以下第三方帐号'
    },
    onlineDevice: {
      deviceType: '设备类型',
      host: '主机',
      loginLocation: '登录地点',
      operatingSystem: '操作系统',
      browser: '浏览器',
      loginTime: '登录时间',
      operation: '操作',
      forceLogout: '强退'
    }
  },
  // 菜单管理页面国际化
  menu: {
    menuName: '菜单名称',
    menuNamePlaceholder: '请输入菜单名称',
    status: '状态',
    menuStatus: '菜单状态',
    icon: '图标',
    sort: '排序',
    permissions: '权限标识',
    component: '组件路径',
    createTime: '创建时间',
    operation: '操作',
    search: '搜索',
    reset: '重置',
    add: '新增',
    expandCollapse: '展开/折叠',
    cascadeDelete: '级联删除',
    edit: '修改',
    delete: '删除',
    parentMenu: '上级菜单',
    selectParentMenu: '选择上级菜单',
    menuType: '菜单类型',
    directory: '目录',
    menu: '菜单',
    button: '按钮',
    menuIcon: '菜单图标',
    displaySort: '显示排序',
    isExternalLink: '是否外链',
    yes: '是',
    no: '否',
    routePath: '路由地址',
    routePathPlaceholder: '请输入路由地址',
    componentPath: '组件路径',
    componentPathPlaceholder: '请输入组件路径',
    permissionChar: '权限字符',
    permissionCharPlaceholder: '请输入权限标识',
    routeParams: '路由参数',
    routeParamsPlaceholder: '请输入路由参数',
    isCache: '是否缓存',
    cache: '缓存',
    noCache: '不缓存',
    displayStatus: '显示状态',
    confirm: '确 定',
    cancel: '取 消',
    addMenu: '添加菜单',
    editMenu: '修改菜单',
    cascadeDeleteMenu: '级联删除菜单',
    mainCategory: '主类目',
    tooltips: {
      externalLink: '选择是外链则路由地址需要以`http(s)://`开头',
      routePath: '访问的路由地址，如：`user`，如外网地址需内链访问则以`http(s)://`开头',
      componentPath: '访问的组件路径，如：`system/user/index`，默认在`views`目录下',
      permissionChar: '控制器中定义的权限字符，如：@SaCheckPermission(\'system:user:list\')',
      routeParams: '访问路由的默认传递参数，如：`{"id": 1, "name": "ry"}`',
      isCache: '选择是则会被`keep-alive`缓存，需要匹配组件的`name`和地址保持一致',
      displayStatus: '选择隐藏则路由将不会出现在侧边栏，但仍然可以访问',
      menuStatus: '选择停用则路由将不会出现在侧边栏，也不能被访问'
    },
    validation: {
      menuNameRequired: '菜单名称不能为空',
      sortRequired: '菜单顺序不能为空',
      routePathRequired: '路由地址不能为空'
    },
    messages: {
      operationSuccess: '操作成功',
      deleteSuccess: '删除成功',
      deleteConfirm: '是否确认删除名称为"{name}"的数据项?',
      selectMenuToDelete: '请选择要删除的菜单',
      loading: '加载中，请稍候'
    }
  },
  // 部门管理页面国际化
  dept: {
    deptName: '部门名称',
    deptNamePlaceholder: '请输入部门名称',
    deptCategory: '类别编码',
    deptCategoryPlaceholder: '请输入类别编码',
    status: '状态',
    deptStatus: '部门状态',
    sort: '排序',
    createTime: '创建时间',
    operation: '操作',
    search: '搜索',
    reset: '重置',
    add: '新增',
    expandCollapse: '展开/折叠',
    edit: '修改',
    delete: '删除',
    parentDept: '上级部门',
    selectParentDept: '选择上级部门',
    displaySort: '显示排序',
    leader: '负责人',
    selectLeader: '请选择负责人',
    phone: '联系电话',
    phonePlaceholder: '请输入联系电话',
    email: '邮箱',
    emailPlaceholder: '请输入邮箱',
    deptStatusLabel: '部门状态',
    confirm: '确 定',
    cancel: '取 消',
    addDept: '添加部门',
    editDept: '修改部门',
    validation: {
      parentDeptRequired: '上级部门不能为空',
      deptNameRequired: '部门名称不能为空',
      sortRequired: '显示排序不能为空',
      emailFormat: '请输入正确的邮箱地址',
      phoneFormat: '请输入正确的手机号码'
    },
    messages: {
      operationSuccess: '操作成功',
      deleteSuccess: '删除成功',
      deleteConfirm: '是否确认删除名称为"{name}"的数据项?'
    }
  },
  // 用户管理页面国际化
  user: {
    deptNamePlaceholder: '请输入部门名称',
    userName: '用户名称',
    userNamePlaceholder: '请输入用户名称',
    nickName: '用户昵称',
    nickNamePlaceholder: '请输入用户昵称',
    phoneNumber: '手机号码',
    phoneNumberPlaceholder: '请输入手机号码',
    status: '状态',
    userStatus: '用户状态',
    createTime: '创建时间',
    startDate: '开始日期',
    endDate: '结束日期',
    search: '搜索',
    reset: '重置',
    add: '新增',
    edit: '修改',
    delete: '删除',
    more: '更多',
    downloadTemplate: '下载模板',
    importData: '导入数据',
    exportData: '导出数据',
    userId: '用户编号',
    dept: '部门',
    operation: '操作',
    resetPassword: '重置密码',
    assignRole: '分配角色',
    belongDept: '归属部门',
    selectBelongDept: '请选择归属部门',
    email: '邮箱',
    emailPlaceholder: '请输入邮箱',
    password: '用户密码',
    passwordPlaceholder: '请输入用户密码',
    gender: '用户性别',
    selectGender: '请选择',
    post: '岗位',
    selectPost: '请选择',
    role: '角色',
    selectRole: '请选择',
    remark: '备注',
    remarkPlaceholder: '请输入内容',
    confirm: '确 定',
    cancel: '取 消',
    addUser: '新增用户',
    editUser: '修改用户',
    userImport: '用户导入',
    dragFileHere: '将文件拖到此处，或',
    clickUpload: '点击上传',
    updateExistingData: '是否更新已经存在的用户数据',
    fileFormatTip: '仅允许导入xls、xlsx格式文件。',
    validation: {
      userNameRequired: '用户名称不能为空',
      userNameLength: '用户名称长度必须介于 2 和 20 之间',
      nickNameRequired: '用户昵称不能为空',
      passwordRequired: '用户密码不能为空',
      passwordLength: '用户密码长度必须介于 5 和 20 之间',
      passwordPattern: '不能包含非法字符：< > " \' \\ |',
      emailFormat: '请输入正确的邮箱地址',
      phoneFormat: '请输入正确的手机号码',
      roleRequired: '用户角色不能为空'
    },
    messages: {
      operationSuccess: '操作成功',
      deleteSuccess: '删除成功',
      deleteConfirm: '是否确认删除用户编号为"{id}"的数据项？',
      enableConfirm: '确认要"启用""{name}"用户吗?',
      disableConfirm: '确认要"停用""{name}"用户吗?',
      enableSuccess: '启用成功',
      disableSuccess: '停用成功',
      resetPasswordTitle: '请输入"{name}"的新密码',
      resetPasswordSuccess: '修改成功，新密码是：{password}',
      resetPasswordLengthError: '用户密码长度必须介于 5 和 20 之间',
      resetPasswordPatternError: '不能包含非法字符：< > " \' \\ |',
      importResult: '导入结果'
    }
  },
  // 角色管理页面国际化
  role: {
    // 基础字段
    roleId: '角色编号',
    roleName: '角色名称',
    roleKey: '权限字符',
    roleSort: '显示顺序',
    status: '状态',
    createTime: '创建时间',
    remark: '备注',
    
    // 操作按钮
    add: '新增',
    edit: '修改',
    delete: '删除',
    export: '导出',
    search: '搜索',
    reset: '重置',
    submit: '确定',
    cancel: '取消',
    close: '关闭',
    
    // 搜索表单
    searchPlaceholder: {
      roleName: '请输入角色名称',
      roleKey: '请输入权限字符',
      status: '角色状态',
      startDate: '开始日期',
      endDate: '结束日期'
    },
    
    // 表单字段
    roleOrder: '角色顺序',
    menuPermission: '菜单权限',
    dataPermission: '数据权限',
    permissionScope: '权限范围',
    
    // 表单占位符
    placeholder: {
      roleName: '请输入角色名称',
      roleKey: '请输入权限字符',
      remark: '请输入内容'
    },
    
    // 验证规则
    rules: {
      roleName: '角色名称不能为空',
      roleKey: '权限字符不能为空',
      roleSort: '角色顺序不能为空'
    },
    
    // 权限字符提示
    roleKeyTip: "控制器中定义的权限字符，如：{'@'}SaCheckRole('admin')",
    
    // 菜单权限操作
    menuPermissions: {
      expandCollapse: '展开/折叠',
      selectAll: '全选/全不选',
      parentChild: '父子联动',
      loading: '加载中，请稍候'
    },
    
    // 数据权限选项
    dataScope: {
      all: '全部数据权限',
      custom: '自定数据权限',
      dept: '本部门数据权限',
      deptAndBelow: '本部门及以下数据权限',
      self: '仅本人数据权限',
      deptBelowOrSelf: '部门及以下或本人数据权限'
    },
    
    // 消息提示
    messages: {
      deleteConfirm: '是否确认删除角色编号为{id}数据项目',
      deleteSuccess: '删除成功',
      addSuccess: '新增成功',
      editSuccess: '修改成功',
      operationSuccess: '操作成功',
      statusChangeConfirm: '确认要"{action}""{name}"角色吗?',
      statusChangeSuccess: '{action}成功',
      enable: '启用',
      disable: '停用'
    },
    
    // 对话框标题
    dialog: {
      add: '添加角色',
      edit: '修改角色',
      dataScope: '分配数据权限'
    },
    
    // 表格列标题
    table: {
      roleId: '角色编号',
      roleName: '角色名称',
      roleKey: '权限字符',
      roleSort: '显示顺序',
      status: '状态',
      createTime: '创建时间',
      operation: '操作'
    },
    
    // 工具提示
    tooltip: {
      edit: '修改',
      delete: '删除',
      dataScope: '数据权限',
      assignUser: '分配用户'
    },
    
    // 授权用户管理
    authUser: {
      title: '分配用户',
      addUser: '添加用户',
      batchCancel: '批量取消授权',
      cancelAuth: '取消授权',
      selectUser: '选择用户',
      cancelAuthConfirm: '确认要取消该用户"{name}"角色吗？',
      batchCancelConfirm: '是否取消选中用户授权数据项?',
      cancelAuthSuccess: '取消授权成功',
      assignSuccess: '分配成功',
      selectUserTip: '请选择要分配的用户',
      
      // 表格列标题
      table: {
        userName: '用户名称',
        nickName: '用户昵称',
        email: '邮箱',
        phonenumber: '手机',
        status: '状态',
        createTime: '创建时间',
        operation: '操作'
      }
    }
  },
  // Surge活动条目管理页面国际化
  surgeItem: {
    // 基础字段
    activityId: '活动ID',
    title: '活动标题',
    type: '活动类型',
    description: '活动描述',
    status: '状态',
    label: '活动标签',
    coverImage: '介绍图像URL',
    createTime: '创建时间',
    
    // 操作按钮
    add: '新增',
    edit: '修改',
    delete: '删除',
    export: '导出',
    search: '搜索',
    reset: '重置',
    submit: '确定',
    cancel: '取消',
    
    // 搜索表单占位符
    searchPlaceholder: {
      title: '请输入活动标题',
      description: '请输入活动描述',
      label: '请输入活动标签'
    },
    
    // 表单占位符
    placeholder: {
      title: '请输入活动标题',
      description: '请输入活动描述',
      label: '请输入活动标签',
      type: '请选择活动类型',
      status: '请选择状态'
    },
    
    // 活动类型选项
    typeOptions: {
      activity: '活动(activity)',
      party: '聚会(party)'
    },
    
    // 状态选项
    statusOptions: {
      enable: '启用',
      disable: '禁用'
    },
    
    // 验证规则
    rules: {
      activityId: '活动ID不能为空',
      type: '活动类型不能为空',
      title: '活动标题不能为空',
      coverImage: '介绍图像URL不能为空',
      description: '活动描述不能为空',
      status: '状态不能为空'
    },
    
    // 表格列标题
    table: {
      activityId: '活动ID',
      title: '活动标题',
      type: '活动类型',
      description: '活动描述',
      status: '状态',
      label: '活动标签',
      operation: '操作'
    },
    
    // 对话框标题
    dialog: {
      add: '添加活动条目',
      edit: '修改活动条目'
    },
    
    // 消息提示
    messages: {
      operationSuccess: '操作成功',
      deleteSuccess: '删除成功',
      deleteConfirm: '是否确认删除活动条目编号为"{id}"的数据项？',
      selectToDelete: '请选择要删除的数据'
    },
    
    // 工具提示
    tooltip: {
      edit: '修改',
      delete: '删除'
    }
  },
  // 活动价格管理页面国际化
  activityPrice: {
    // 基础字段
    priceId: '价格ID',
    activityId: '关联的活动ID',
    peopleCount: '人数',
    weekdayPrice: '工作日价格',
    weekendPrice: '周末价格',
    
    // 操作按钮
    add: '新增',
    edit: '修改',
    delete: '删除',
    export: '导出',
    search: '搜索',
    reset: '重置',
    submit: '确定',
    cancel: '取消',
    
    // 搜索表单占位符
    searchPlaceholder: {
      peopleCount: '请输入人数',
      weekdayPrice: '请输入工作日价格',
      weekendPrice: '请输入周末价格'
    },
    
    // 表单占位符
    placeholder: {
      activityId: '请输入关联的活动ID',
      peopleCount: '请输入人数',
      weekdayPrice: '请输入工作日价格',
      weekendPrice: '请输入周末价格'
    },
    
    // 验证规则
    rules: {
      priceId: '价格ID不能为空',
      activityId: '关联的活动ID不能为空',
      peopleCount: '人数不能为空',
      weekdayPrice: '工作日价格不能为空',
      weekendPrice: '周末价格不能为空'
    },
    
    // 表格列标题
    table: {
      peopleCount: '人数',
      weekdayPrice: '工作日价格',
      weekendPrice: '周末价格',
      operation: '操作'
    },
    
    // 对话框标题
    dialog: {
      add: '添加活动价格',
      edit: '修改活动价格'
    },
    
    // 消息提示
    messages: {
      operationSuccess: '操作成功',
      deleteSuccess: '删除成功',
      deleteConfirm: '是否确认删除活动价格编号为"{id}"的数据项？',
      selectToDelete: '请选择要删除的数据'
    },
    
    // 工具提示
    tooltip: {
      edit: '修改',
      delete: '删除'
    }
  },
  // 轮播图配置管理页面国际化
  slideshowConfig: {
    // 基础字段
    id: '主键',
    imageUrl: '图片地址',
    title: '标题',
    type: '位置',
    description: '概要描述',
    detail: '细节描述',
    orderNum: '排序号',
    
    // 操作按钮
    add: '新增',
    edit: '修改',
    delete: '删除',
    export: '导出',
    search: '搜索',
    reset: '重置',
    submit: '确定',
    cancel: '取消',
    
    // 搜索表单占位符
    searchPlaceholder: {
      title: '请输入标题',
      type: '请选择位置',
      orderNum: '请输入排序号'
    },
    
    // 表单占位符
    placeholder: {
      title: '请输入标题',
      description: '请输入内容',
      detail: '请输入内容',
      type: '请选择位置',
      orderNum: '请输入排序号'
    },
    
    // 位置选项
    typeOptions: {
      top: '顶部',
      middle: '中间'
    },
    
    // 验证规则
    rules: {
      id: '主键不能为空',
      imageUrl: '图片地址不能为空',
      title: '标题不能为空',
      type: '位置不能为空',
      orderNum: '排序号不能为空'
    },
    
    // 表格列标题
    table: {
      image: '轮播图片',
      title: '标题',
      description: '概要描述',
      type: '位置',
      orderNum: '排序',
      operation: '操作',
      noImage: '暂无图片'
    },
    
    // 对话框标题
    dialog: {
      add: '添加轮播图配置',
      edit: '修改轮播图配置'
    },
    
    // 消息提示
    messages: {
      operationSuccess: '操作成功',
      deleteSuccess: '删除成功',
      deleteConfirm: '是否确认删除轮播图配置编号为"{id}"的数据项？',
      selectToDelete: '请选择要删除的数据'
    },
    
    // 工具提示
    tooltip: {
      edit: '修改',
      delete: '删除'
    }
  },
  // 活动时间段管理页面国际化
  activityTimeSlots: {
    // 基础字段
    slotId: '时间段ID',
    activityId: '关联的活动ID',
    startTime: '开始时间',
    endTime: '结束时间',
    reserveNumber: '最大可用数量',
    
    // 操作按钮
    add: '新增',
    edit: '修改',
    delete: '删除',
    export: '导出',
    search: '搜索',
    reset: '重置',
    submit: '确定',
    cancel: '取消',
    
    // 表单占位符
    placeholder: {
      activityId: '请输入关联的活动ID',
      startTime: '请选择开始时间',
      endTime: '请选择结束时间',
      reserveNumber: '请输入最大可用数量'
    },
    
    // 验证规则
    rules: {
      slotId: '时间段ID不能为空',
      activityId: '关联的活动ID不能为空',
      startTime: '开始时间不能为空',
      endTime: '结束时间不能为空',
      reserveNumber: '最大可用数量不能为空',
      reserveNumberRange: '最大可用数量必须在1-999之间'
    },
    
    // 表格列标题
    table: {
      startTime: '开始时间',
      endTime: '结束时间',
      reserveNumber: '最大可用数量',
      operation: '操作'
    },
    
    // 对话框标题
    dialog: {
      add: '添加活动时间段',
      edit: '修改活动时间段'
    },
    
    // 消息提示
    messages: {
      operationSuccess: '操作成功',
      deleteSuccess: '删除成功',
      deleteConfirm: '是否确认删除活动时间段编号为"{id}"的数据项？',
      selectToDelete: '请选择要删除的数据'
    },
    
    // 工具提示
    tooltip: {
      edit: '修改',
      delete: '删除'
    }
  },
  // 不可用日期管理页面国际化
  unavailableDates: {
    // 页面标题和操作
    batchOperation: '批量操作',
    batchSetUnavailable: '批量设为不可用',
    backToToday: '回到今天',
    setAsUnavailable: '设为不可用',
    setAsAvailable: '设为可用',
    
    // 日期状态
    available: '可用',
    unavailable: '不可用',
    
    // 星期
    weekdays: {
      sunday: '周日',
      monday: '周一',
      tuesday: '周二',
      wednesday: '周三',
      thursday: '周四',
      friday: '周五',
      saturday: '周六'
    },
    
    // 表单占位符
    placeholder: {
      selectMonth: '选择月份',
      enterReason: '请输入不可用原因（选填）'
    },
    
    // 对话框
    dialog: {
      setUnavailableDate: '设置不可用日期',
      date: '日期',
      reason: '原因',
      confirm: '确 定',
      cancel: '取 消'
    },
    
    // 消息提示
    messages: {
      setSuccess: '设置成功',
      setFailed: '设置失败',
      enableSuccess: '启用成功',
      enableFailed: '启用失败',
      batchSetSuccess: '批量设置成功',
      batchSetFailed: '批量设置失败',
      getDataFailed: '获取数据失败',
      selectMonthAndWeekdays: '请选择月份和星期',
      confirmEnable: '确认要启用 {date} 这一天吗？',
      confirmBatchSet: '确认要将 {year}年{month}月 的 {weekdays} 设置为不可用吗？'
    }
  },
  // 预约管理页面国际化
  reservation: {
    // 基础字段
    reservationId: '预约ID',
    activityId: '关联的活动ID',
    slotId: '关联的时间段',
    reservationDate: '预约日期',
    email: '预约人邮箱',
    status: '状态',
    reservationCode: '预约编号',
    number: '小时数',
    fullName: '名字',
    phoneNumber: '电话',
    price: '价格',
    peopleCount: '人数',
    reserveStartTime: '预约开始时间',
    reserveEndTime: '预约结束时间',
    
    // 操作按钮
    add: '新增',
    edit: '修改',
    delete: '删除',
    export: '导出',
    search: '搜索',
    reset: '重置',
    submit: '确定',
    cancel: '取消',
    
    // 搜索表单占位符
    searchPlaceholder: {
      email: '请输入预约人邮箱',
      status: '请选择状态',
      fullName: '请输入名字',
      phoneNumber: '请输入电话',
      peopleCount: '请输入人数'
    },
    
    // 表单占位符
    placeholder: {
      activityId: '活动ID（不可修改）',
      slotId: '请选择时间段',
      reservationDate: '请选择预约日期',
      email: '请输入预约人邮箱',
      status: '请选择状态',
      number: '请输入小时数',
      fullName: '请输入名字',
      phoneNumber: '请输入电话',
      price: '请输入价格',
      peopleCount: '请输入人数',
      reserveStartTime: '请选择预约开始时间',
      reserveEndTime: '请选择预约结束时间'
    },
    
    // 状态选项
    statusOptions: {
      pending: '待确认',
      confirmed: '已确认',
      cancelled: '已取消',
      attended: '已参加'
    },
    
    // 验证规则
    rules: {
      reservationId: '预约ID不能为空',
      activityId: '关联的活动ID不能为空',
      slotId: '关联的时间段ID不能为空',
      reservationDate: '预约日期不能为空',
      email: '预约人邮箱不能为空',
      status: '状态不能为空'
    },
    
    // 表格列标题
    table: {
      reservationId: '预约ID',
      reservationDate: '预约日期',
      slotStartTime: '预约开始时间',
      slotEndTime: '预约结束时间',
      email: '预约人邮箱',
      status: '状态',
      number: '小时数',
      fullName: '名字',
      phoneNumber: '电话',
      price: '价格',
      peopleCount: 'Party人数',
      operation: '操作'
    },
    
    // 对话框标题
    dialog: {
      add: '添加预约',
      edit: '修改预约'
    },
    
    // 消息提示
    messages: {
      operationSuccess: '操作成功',
      deleteSuccess: '删除成功',
      deleteConfirm: '是否确认删除预约编号为"{id}"的数据项？',
      cancelSuccess: '取消预约成功',
      cancelConfirm: '是否确认取消预约编号为"{id}"的预约？',
      getTimeSlotsListFailed: '获取时间段列表失败',
      getReservationListFailed: '获取预约列表失败',
      unknownStatus: '未知状态'
    },
    
    // 工具提示
    tooltip: {
      edit: '修改',
      delete: '删除',
      cancel: '取消预约'
    },
    
    // 其他文本
    activityIdEditTip: '活动ID在编辑模式下不可修改',
    selectedTimeSlot: '已选择时间段：',
    maxReservable: '最大可预约数量:',
    currentStatus: '当前状态：'
  },
  // 邮箱模板管理页面国际化
  emailTemplate: {
    // 基础字段
    id: '主键ID',
    emailTemplate: '模板内容',
    status: '状态',
    remark: '邮箱模板',
    
    // 操作按钮
    add: '新增',
    edit: '修改',
    delete: '删除',
    export: '导出',
    search: '搜索',
    reset: '重置',
    submit: '确定',
    cancel: '取消',
    
    // 搜索表单占位符
    searchPlaceholder: {
      status: '请选择状态'
    },
    
    // 表单占位符
    placeholder: {
      remark: '请选择模板',
      status: '请选择状态'
    },
    
    // 状态选项
    statusOptions: {
      available: '可用',
      unavailable: '不可用'
    },
    
    // 验证规则
    rules: {
      id: '主键ID不能为空',
      emailTemplate: '邮箱模板内容不能为空',
      status: '状态不能为空',
      remark: '邮箱模板类型不能为空'
    },
    
    // 表格列标题
    table: {
      remark: '邮箱模板',
      emailTemplate: '模板内容',
      status: '状态',
      operation: '操作'
    },
    
    // 对话框标题
    dialog: {
      add: '添加邮箱模板',
      edit: '修改邮箱模板'
    },
    
    // 消息提示
    messages: {
      operationSuccess: '操作成功',
      deleteSuccess: '删除成功',
      deleteConfirm: '是否确认删除邮箱模板编号为"{id}"的数据项？',
      getDictDataFailed: '获取字典数据失败'
    },
    
    // 工具提示
    tooltip: {
      edit: '修改',
      delete: '删除'
    }
  },
  // 导航栏国际化
  navbar: {
    full: '全屏',
    language: '语言',
    dashboard: '首页',
    document: '项目文档',
    message: '消息',
    layoutSize: '布局大小',
    selectTenant: '选择租户',
    layoutSetting: '布局设置',
    personalCenter: '个人中心',
    logout: '退出登录'
  }
};
