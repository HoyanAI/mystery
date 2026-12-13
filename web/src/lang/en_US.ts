export default {
  // 路由国际化
  route: {
    dashboard: 'Dashboard',
    document: 'Document'
  },
  // 登录页面国际化
  login: {
    tenant: 'Tenant',
    welcome: 'Welcome back',
    subtitle: 'Sign in to manage your platform',
    tagline: 'Sign in to continue to the Mystery Visitor Management System.',
    refresh: 'Refresh',
    or: 'or',
    openFromWorkbench: 'Please open from your workbench',
    failed: 'Login failed',
    captchaLoadFailed: 'Could not load the verification code. Please retry.',
    selectPlaceholder: 'Please select/enter a company name',
    username: 'Username',
    password: 'Password',
    login: 'Login',
    logging: 'Logging...',
    code: 'Verification Code',
    rememberPassword: 'Remember me',
    switchRegisterPage: 'Sign up now',
    rule: {
      tenantId: {
        required: 'Please enter your tenant id'
      },
      username: {
        required: 'Please enter your account'
      },
      password: {
        required: 'Please enter your password'
      },
      code: {
        required: 'Please enter a verification code'
      }
    },
    social: {
      wechat: 'Wechat Login',
      maxkey: 'MaxKey Login',
      topiam: 'TopIam Login',
      gitee: 'Gitee Login',
      github: 'Github Login'
    }
  },
  // 注册页面国际化
  register: {
    selectPlaceholder: 'Please select/enter a company name',
    username: 'Username',
    password: 'Password',
    confirmPassword: 'Confirm Password',
    register: 'Register',
    registering: 'Registering...',
    registerSuccess: 'Congratulations, your {username} account has been registered!',
    code: 'Verification Code',
    switchLoginPage: 'Log in with an existing account',
    rule: {
      tenantId: {
        required: 'Please enter your tenant id'
      },
      username: {
        required: 'Please enter your account',
        length: 'The length of the user account must be between {min} and {max}'
      },
      password: {
        required: 'Please enter your password',
        length: 'The user password must be between {min} and {max} in length',
        pattern: "Can't contain illegal characters: {strings}"
      },
      code: {
        required: 'Please enter a verification code'
      },
      confirmPassword: {
        required: 'Please enter your password again',
        equalToPassword: 'The password entered twice is inconsistent'
      }
    }
  },
  // 个人信息页面国际化
  profile: {
    personalInfo: 'Personal Information',
    basicInfo: 'Basic Information',
    username: 'Username',
    phoneNumber: 'Phone Number',
    email: 'Email Address',
    department: 'Department',
    role: 'Role',
    createTime: 'Create Time',
    tabs: {
      userInfo: 'Basic Information',
      resetPassword: 'Change Password',
      thirdParty: 'Third Party Apps',
      onlineDevice: 'Online Devices'
    },
    userInfo: {
      nickname: 'Nickname',
      phoneNumber: 'Phone Number',
      email: 'Email',
      gender: 'Gender',
      male: 'Male',
      female: 'Female',
      unknown: 'Unknown',
      save: 'Save',
      close: 'Close',
      validation: {
        nickNameRequired: 'Nickname cannot be empty',
        emailRequired: 'Email address cannot be empty',
        emailFormat: 'Please enter a valid email address',
        phoneRequired: 'Phone number cannot be empty',
        phoneFormat: 'Please enter a valid phone number'
      },
      updateSuccess: 'Update successful'
    },
    resetPassword: {
      oldPassword: 'Old Password',
      newPassword: 'New Password',
      confirmPassword: 'Confirm Password',
      oldPasswordPlaceholder: 'Please enter old password',
      newPasswordPlaceholder: 'Please enter new password',
      confirmPasswordPlaceholder: 'Please confirm new password',
      submit: 'Save',
      reset: 'Close',
      validation: {
        oldPasswordRequired: 'Old password cannot be empty',
        newPasswordRequired: 'New password cannot be empty',
        confirmPasswordRequired: 'Confirm password cannot be empty',
        passwordLength: 'Length should be 6 to 20 characters',
        passwordPattern: 'Cannot contain illegal characters: < > " \' \\ |',
        passwordMismatch: 'The two passwords do not match'
      }
    },
    thirdParty: {
      serialNumber: 'No.',
      platform: 'Binding Platform',
      avatar: 'Avatar',
      systemAccount: 'System Account',
      bindTime: 'Bind Time',
      operation: 'Operation',
      unbind: 'Unbind',
      bindDescription: 'You can bind the following third-party accounts'
    },
    onlineDevice: {
      deviceType: 'Device Type',
      host: 'Host',
      loginLocation: 'Login Location',
      operatingSystem: 'Operating System',
      browser: 'Browser',
      loginTime: 'Login Time',
      operation: 'Operation',
      forceLogout: 'Force Logout'
    }
  },
  // 菜单管理页面国际化
  menu: {
    menuName: 'Menu Name',
    menuNamePlaceholder: 'Please enter menu name',
    status: 'Status',
    menuStatus: 'Menu Status',
    icon: 'Icon',
    sort: 'Sort',
    permissions: 'Permissions',
    component: 'Component',
    createTime: 'Create Time',
    operation: 'Operation',
    search: 'Search',
    reset: 'Reset',
    add: 'Add',
    expandCollapse: 'Expand/Collapse',
    cascadeDelete: 'Cascade Delete',
    edit: 'Edit',
    delete: 'Delete',
    parentMenu: 'Parent Menu',
    selectParentMenu: 'Select Parent Menu',
    menuType: 'Menu Type',
    directory: 'Directory',
    menu: 'Menu',
    button: 'Button',
    menuIcon: 'Menu Icon',
    displaySort: 'Display Sort',
    isExternalLink: 'External Link',
    yes: 'Yes',
    no: 'No',
    routePath: 'Route Path',
    routePathPlaceholder: 'Please enter route path',
    componentPath: 'Component Path',
    componentPathPlaceholder: 'Please enter component path',
    permissionChar: 'Permission Character',
    permissionCharPlaceholder: 'Please enter permission identifier',
    routeParams: 'Route Parameters',
    routeParamsPlaceholder: 'Please enter route parameters',
    isCache: 'Cache',
    cache: 'Cache',
    noCache: 'No Cache',
    displayStatus: 'Display Status',
    confirm: 'Confirm',
    cancel: 'Cancel',
    addMenu: 'Add Menu',
    editMenu: 'Edit Menu',
    cascadeDeleteMenu: 'Cascade Delete Menu',
    mainCategory: 'Main Category',
    tooltips: {
      externalLink: 'If external link is selected, the route address needs to start with `http(s)://`',
      routePath: 'The route address to access, such as: `user`, if external address needs internal link access, it starts with `http(s)://`',
      componentPath: 'The component path to access, such as: `system/user/index`, default in the `views` directory',
      permissionChar: 'Permission characters defined in the controller, such as: @SaCheckPermission(\'system:user:list\')',
      routeParams: 'Default parameters passed to access routes, such as: `{"id": 1, "name": "ry"}`',
      isCache: 'If selected, it will be cached by `keep-alive`, and the component `name` needs to match the address',
      displayStatus: 'If hidden is selected, the route will not appear in the sidebar, but can still be accessed',
      menuStatus: 'If disabled is selected, the route will not appear in the sidebar and cannot be accessed'
    },
    validation: {
      menuNameRequired: 'Menu name cannot be empty',
      sortRequired: 'Menu order cannot be empty',
      routePathRequired: 'Route path cannot be empty'
    },
    messages: {
      operationSuccess: 'Operation successful',
      deleteSuccess: 'Delete successful',
      deleteConfirm: 'Are you sure to delete the data item named "{name}"?',
      selectMenuToDelete: 'Please select the menu to delete',
      loading: 'Loading, please wait...'
    }
  },
  // 部门管理页面国际化
  dept: {
    deptName: 'Department Name',
    deptNamePlaceholder: 'Please enter department name',
    deptCategory: 'Category Code',
    deptCategoryPlaceholder: 'Please enter category code',
    status: 'Status',
    deptStatus: 'Department Status',
    sort: 'Sort',
    createTime: 'Create Time',
    operation: 'Operation',
    search: 'Search',
    reset: 'Reset',
    add: 'Add',
    expandCollapse: 'Expand/Collapse',
    edit: 'Edit',
    delete: 'Delete',
    parentDept: 'Parent Department',
    selectParentDept: 'Select Parent Department',
    displaySort: 'Display Sort',
    leader: 'Leader',
    selectLeader: 'Please select leader',
    phone: 'Phone',
    phonePlaceholder: 'Please enter phone number',
    email: 'Email',
    emailPlaceholder: 'Please enter email',
    deptStatusLabel: 'Department Status',
    confirm: 'Confirm',
    cancel: 'Cancel',
    addDept: 'Add Department',
    editDept: 'Edit Department',
    validation: {
      parentDeptRequired: 'Parent department cannot be empty',
      deptNameRequired: 'Department name cannot be empty',
      sortRequired: 'Display sort cannot be empty',
      emailFormat: 'Please enter a valid email address',
      phoneFormat: 'Please enter a valid phone number'
    },
    messages: {
      operationSuccess: 'Operation successful',
      deleteSuccess: 'Delete successful',
      deleteConfirm: 'Are you sure to delete the data item named "{name}"?'
    }
  },
  // 用户管理页面国际化
  user: {
    deptNamePlaceholder: 'Please enter department name',
    userName: 'Username',
    userNamePlaceholder: 'Please enter username',
    nickName: 'Nickname',
    nickNamePlaceholder: 'Please enter nickname',
    phoneNumber: 'Phone Number',
    phoneNumberPlaceholder: 'Please enter phone number',
    status: 'Status',
    userStatus: 'User Status',
    createTime: 'Create Time',
    startDate: 'Start Date',
    endDate: 'End Date',
    search: 'Search',
    reset: 'Reset',
    add: 'Add',
    edit: 'Edit',
    delete: 'Delete',
    more: 'More',
    downloadTemplate: 'Download Template',
    importData: 'Import Data',
    exportData: 'Export Data',
    userId: 'User ID',
    dept: 'Department',
    operation: 'Operation',
    resetPassword: 'Reset Password',
    assignRole: 'Assign Role',
    belongDept: 'Department',
    selectBelongDept: 'Please select department',
    email: 'Email',
    emailPlaceholder: 'Please enter email',
    password: 'Password',
    passwordPlaceholder: 'Please enter password',
    gender: 'Gender',
    selectGender: 'Please select',
    post: 'Post',
    selectPost: 'Please select',
    role: 'Role',
    selectRole: 'Please select',
    remark: 'Remark',
    remarkPlaceholder: 'Please enter content',
    confirm: 'Confirm',
    cancel: 'Cancel',
    addUser: 'Add User',
    editUser: 'Edit User',
    userImport: 'User Import',
    dragFileHere: 'Drag files here, or ',
    clickUpload: 'click to upload',
    updateExistingData: 'Whether to update existing user data',
    fileFormatTip: 'Only xls and xlsx format files are allowed.',
    validation: {
      userNameRequired: 'Username cannot be empty',
      userNameLength: 'Username length must be between 2 and 20',
      nickNameRequired: 'Nickname cannot be empty',
      passwordRequired: 'Password cannot be empty',
      passwordLength: 'Password length must be between 5 and 20',
      passwordPattern: 'Cannot contain illegal characters: < > " \' \\ |',
      emailFormat: 'Please enter a valid email address',
      phoneFormat: 'Please enter a valid phone number',
      roleRequired: 'User role cannot be empty'
    },
    messages: {
      operationSuccess: 'Operation successful',
      deleteSuccess: 'Delete successful',
      deleteConfirm: 'Are you sure to delete the user with ID "{id}"?',
      enableConfirm: 'Are you sure to "enable" user "{name}"?',
      disableConfirm: 'Are you sure to "disable" user "{name}"?',
      enableSuccess: 'Enable successful',
      disableSuccess: 'Disable successful',
      resetPasswordTitle: 'Please enter new password for "{name}"',
      resetPasswordSuccess: 'Modified successfully, new password is: {password}',
      resetPasswordLengthError: 'Password length must be between 5 and 20',
      resetPasswordPatternError: 'Cannot contain illegal characters: < > " \' \\ |',
      importResult: 'Import Result'
    }
  },
  // Role management page internationalization
  role: {
    // Basic fields
    roleId: 'Role ID',
    roleName: 'Role Name',
    roleKey: 'Permission Character',
    roleSort: 'Display Order',
    status: 'Status',
    createTime: 'Create Time',
    remark: 'Remark',
    
    // Operation buttons
    add: 'Add',
    edit: 'Edit',
    delete: 'Delete',
    export: 'Export',
    search: 'Search',
    reset: 'Reset',
    submit: 'Submit',
    cancel: 'Cancel',
    close: 'Close',
    
    // Search form
    searchPlaceholder: {
      roleName: 'Please enter role name',
      roleKey: 'Please enter permission character',
      status: 'Role status',
      startDate: 'Start date',
      endDate: 'End date'
    },
    
    // Form fields
    roleOrder: 'Role Order',
    menuPermission: 'Menu Permission',
    dataPermission: 'Data Permission',
    permissionScope: 'Permission Scope',
    
    // Form placeholders
    placeholder: {
      roleName: 'Please enter role name',
      roleKey: 'Please enter permission character',
      remark: 'Please enter content'
    },
    
    // Validation rules
    rules: {
      roleName: 'Role name cannot be empty',
      roleKey: 'Permission character cannot be empty',
      roleSort: 'Role order cannot be empty'
    },
    
    // Permission character tip
    roleKeyTip: "Permission character defined in controller, e.g.: {'@'}SaCheckRole('admin')",
    
    // Menu permission operations
    menuPermissions: {
      expandCollapse: 'Expand/Collapse',
      selectAll: 'Select All/None',
      parentChild: 'Parent-Child Linkage',
      loading: 'Loading, please wait'
    },
    
    // Data permission options
    dataScope: {
      all: 'All Data Permission',
      custom: 'Custom Data Permission',
      dept: 'Department Data Permission',
      deptAndBelow: 'Department and Below Data Permission',
      self: 'Self Data Permission Only',
      deptBelowOrSelf: 'Department Below or Self Data Permission'
    },
    
    // Messages
    messages: {
      deleteConfirm: 'Are you sure to delete role ID {id} data item?',
      deleteSuccess: 'Delete successful',
      addSuccess: 'Add successful',
      editSuccess: 'Edit successful',
      operationSuccess: 'Operation successful',
      statusChangeConfirm: 'Confirm to "{action}" role "{name}"?',
      statusChangeSuccess: '{action} successful',
      enable: 'Enable',
      disable: 'Disable'
    },
    
    // Dialog titles
    dialog: {
      add: 'Add Role',
      edit: 'Edit Role',
      dataScope: 'Assign Data Permission'
    },
    
    // Table column headers
    table: {
      roleId: 'Role ID',
      roleName: 'Role Name',
      roleKey: 'Permission Character',
      roleSort: 'Display Order',
      status: 'Status',
      createTime: 'Create Time',
      operation: 'Operation'
    },
    
    // Tooltips
    tooltip: {
      edit: 'Edit',
      delete: 'Delete',
      dataScope: 'Data Permission',
      assignUser: 'Assign User'
    },
    
    // Authorized user management
    authUser: {
      title: 'Assign User',
      addUser: 'Add User',
      batchCancel: 'Batch Cancel Authorization',
      cancelAuth: 'Cancel Authorization',
      selectUser: 'Select User',
      cancelAuthConfirm: 'Confirm to cancel user "{name}" role?',
      batchCancelConfirm: 'Cancel selected user authorization data items?',
      cancelAuthSuccess: 'Cancel authorization successful',
      assignSuccess: 'Assignment successful',
      selectUserTip: 'Please select users to assign',
      
      // Table column headers
      table: {
        userName: 'User Name',
        nickName: 'Nick Name',
        email: 'Email',
        phonenumber: 'Phone',
        status: 'Status',
        createTime: 'Create Time',
        operation: 'Operation'
      }
    }
  },
  // Surge Activity Item Management Page Internationalization
  surgeItem: {
    // Basic fields
    activityId: 'Activity ID',
    title: 'Activity Title',
    type: 'Activity Type',
    description: 'Description',
    status: 'Status',
    label: 'Activity Label',
    coverImage: 'Cover Image',
    createTime: 'Create Time',
    
    // Operation buttons
    add: 'Add',
    edit: 'Edit',
    delete: 'Delete',
    export: 'Export',
    search: 'Search',
    reset: 'Reset',
    submit: 'Submit',
    cancel: 'Cancel',
    
    // Search form placeholders
    searchPlaceholder: {
      title: 'Please enter activity title',
      description: 'Please enter activity description',
      label: 'Please enter activity label'
    },
    
    // Form placeholders
    placeholder: {
      title: 'Please enter activity title',
      description: 'Please enter activity description',
      label: 'Please enter activity label',
      type: 'Please select activity type',
      status: 'Please select status'
    },
    
    // Activity type options
    typeOptions: {
      activity: 'Activity',
      party: 'Party'
    },
    
    // Status options
    statusOptions: {
      enable: 'Enable',
      disable: 'Disable'
    },
    
    // Validation rules
    rules: {
      activityId: 'Activity ID cannot be empty',
      type: 'Activity type cannot be empty',
      title: 'Activity title cannot be empty',
      coverImage: 'Cover image URL cannot be empty',
      description: 'Activity description cannot be empty',
      status: 'Status cannot be empty'
    },
    
    // Table column headers
    table: {
      activityId: 'Activity ID',
      title: 'Activity Title',
      type: 'Activity Type',
      description: 'Activity Description',
      status: 'Status',
      label: 'Activity Label',
      operation: 'Operation'
    },
    
    // Dialog titles
    dialog: {
      add: 'Add Activity Item',
      edit: 'Edit Activity Item'
    },
    
    // Messages
    messages: {
      operationSuccess: 'Operation successful',
      deleteSuccess: 'Delete successful',
      deleteConfirm: 'Are you sure to delete activity item with ID "{id}"?',
      selectToDelete: 'Please select data to delete'
    },
    
    // Tooltips
    tooltip: {
      edit: 'Edit',
      delete: 'Delete'
    }
  },
  // Activity Price Management Page Internationalization
  activityPrice: {
    // Basic fields
    priceId: 'Price ID',
    activityId: 'Related Activity ID',
    peopleCount: 'People Count',
    weekdayPrice: 'Weekday Price',
    weekendPrice: 'Weekend Price',
    
    // Operation buttons
    add: 'Add',
    edit: 'Edit',
    delete: 'Delete',
    export: 'Export',
    search: 'Search',
    reset: 'Reset',
    submit: 'Submit',
    cancel: 'Cancel',
    
    // Search form placeholders
    searchPlaceholder: {
      peopleCount: 'Please enter people count',
      weekdayPrice: 'Please enter weekday price',
      weekendPrice: 'Please enter weekend price'
    },
    
    // Form placeholders
    placeholder: {
      activityId: 'Please enter related activity ID',
      peopleCount: 'Please enter people count',
      weekdayPrice: 'Please enter weekday price',
      weekendPrice: 'Please enter weekend price'
    },
    
    // Validation rules
    rules: {
      priceId: 'Price ID cannot be empty',
      activityId: 'Related activity ID cannot be empty',
      peopleCount: 'People count cannot be empty',
      weekdayPrice: 'Weekday price cannot be empty',
      weekendPrice: 'Weekend price cannot be empty'
    },
    
    // Table column headers
    table: {
      peopleCount: 'People Count',
      weekdayPrice: 'Weekday Price',
      weekendPrice: 'Weekend Price',
      operation: 'Operation'
    },
    
    // Dialog titles
    dialog: {
      add: 'Add Activity Price',
      edit: 'Edit Activity Price'
    },
    
    // Messages
    messages: {
      operationSuccess: 'Operation successful',
      deleteSuccess: 'Delete successful',
      deleteConfirm: 'Are you sure to delete activity price with ID "{id}"?',
      selectToDelete: 'Please select data to delete'
    },
    
    // Tooltips
    tooltip: {
      edit: 'Edit',
      delete: 'Delete'
    }
  },
  // Slideshow Configuration Management Page Internationalization
  slideshowConfig: {
    // Basic fields
    id: 'ID',
    imageUrl: 'Image URL',
    title: 'Title',
    type: 'Position',
    description: 'Description',
    detail: 'Detail Description',
    orderNum: 'Order Number',
    
    // Operation buttons
    add: 'Add',
    edit: 'Edit',
    delete: 'Delete',
    export: 'Export',
    search: 'Search',
    reset: 'Reset',
    submit: 'Submit',
    cancel: 'Cancel',
    
    // Search form placeholders
    searchPlaceholder: {
      title: 'Please enter title',
      type: 'Please select position',
      orderNum: 'Please enter order number'
    },
    
    // Form placeholders
    placeholder: {
      title: 'Please enter title',
      description: 'Please enter content',
      detail: 'Please enter content',
      type: 'Please select position',
      orderNum: 'Please enter order number'
    },
    
    // Position options
    typeOptions: {
      top: 'Top',
      middle: 'Middle'
    },
    
    // Validation rules
    rules: {
      id: 'ID cannot be empty',
      imageUrl: 'Image URL cannot be empty',
      title: 'Title cannot be empty',
      type: 'Position cannot be empty',
      orderNum: 'Order number cannot be empty'
    },
    
    // Table column headers
    table: {
      image: 'Slideshow Image',
      title: 'Title',
      description: 'Description',
      type: 'Position',
      orderNum: 'Order',
      operation: 'Operation',
      noImage: 'No Image'
    },
    
    // Dialog titles
    dialog: {
      add: 'Add Slideshow Configuration',
      edit: 'Edit Slideshow Configuration'
    },
    
    // Messages
    messages: {
      operationSuccess: 'Operation successful',
      deleteSuccess: 'Delete successful',
      deleteConfirm: 'Are you sure to delete slideshow configuration with ID "{id}"?',
      selectToDelete: 'Please select data to delete'
    },
    
    // Tooltips
    tooltip: {
      edit: 'Edit',
      delete: 'Delete'
    }
  },
  // Activity Time Slots Management Page Internationalization
  activityTimeSlots: {
    // Basic fields
    slotId: 'Slot ID',
    activityId: 'Related Activity ID',
    startTime: 'Start Time',
    endTime: 'End Time',
    reserveNumber: 'Max Available Quantity',
    
    // Operation buttons
    add: 'Add',
    edit: 'Edit',
    delete: 'Delete',
    export: 'Export',
    search: 'Search',
    reset: 'Reset',
    submit: 'Submit',
    cancel: 'Cancel',
    
    // Form placeholders
    placeholder: {
      activityId: 'Please enter related activity ID',
      startTime: 'Please select start time',
      endTime: 'Please select end time',
      reserveNumber: 'Please enter max available quantity'
    },
    
    // Validation rules
    rules: {
      slotId: 'Slot ID cannot be empty',
      activityId: 'Related activity ID cannot be empty',
      startTime: 'Start time cannot be empty',
      endTime: 'End time cannot be empty',
      reserveNumber: 'Max available quantity cannot be empty',
      reserveNumberRange: 'Max available quantity must be between 1-999'
    },
    
    // Table column headers
    table: {
      startTime: 'Start Time',
      endTime: 'End Time',
      reserveNumber: 'Max Available Quantity',
      operation: 'Operation'
    },
    
    // Dialog titles
    dialog: {
      add: 'Add Activity Time Slot',
      edit: 'Edit Activity Time Slot'
    },
    
    // Messages
    messages: {
      operationSuccess: 'Operation successful',
      deleteSuccess: 'Delete successful',
      deleteConfirm: 'Are you sure to delete activity time slot with ID "{id}"?',
      selectToDelete: 'Please select data to delete'
    },
    
    // Tooltips
    tooltip: {
      edit: 'Edit',
      delete: 'Delete'
    }
  },
  // Unavailable Dates Management Page Internationalization
  unavailableDates: {
    // Page titles and operations
    batchOperation: 'Batch Operation',
    batchSetUnavailable: 'Batch Set Unavailable',
    backToToday: 'Back to Today',
    setAsUnavailable: 'Set as Unavailable',
    setAsAvailable: 'Set as Available',
    
    // Date status
    available: 'Available',
    unavailable: 'Unavailable',
    
    // Weekdays
    weekdays: {
      sunday: 'Sun',
      monday: 'Mon',
      tuesday: 'Tue',
      wednesday: 'Wed',
      thursday: 'Thu',
      friday: 'Fri',
      saturday: 'Sat'
    },
    
    // Form placeholders
    placeholder: {
      selectMonth: 'Select Month',
      enterReason: 'Please enter reason (optional)'
    },
    
    // Dialog
    dialog: {
      setUnavailableDate: 'Set Unavailable Date',
      date: 'Date',
      reason: 'Reason',
      confirm: 'Confirm',
      cancel: 'Cancel'
    },
    
    // Messages
    messages: {
      setSuccess: 'Set successfully',
      setFailed: 'Set failed',
      enableSuccess: 'Enable successfully',
      enableFailed: 'Enable failed',
      batchSetSuccess: 'Batch set successfully',
      batchSetFailed: 'Batch set failed',
      getDataFailed: 'Failed to get data',
      selectMonthAndWeekdays: 'Please select month and weekdays',
      confirmEnable: 'Are you sure to enable {date}?',
      confirmBatchSet: 'Are you sure to set {weekdays} in {year}/{month} as unavailable?'
    }
  },
  // Reservation Management Page Internationalization
  reservation: {
    // Basic fields
    reservationId: 'Reservation ID',
    activityId: 'Related Activity ID',
    slotId: 'Related Time Slot',
    reservationDate: 'Reservation Date',
    email: 'Reservant Email',
    status: 'Status',
    reservationCode: 'Reservation Code',
    number: 'Hours',
    fullName: 'Full Name',
    phoneNumber: 'Phone Number',
    price: 'Price',
    peopleCount: 'People Count',
    reserveStartTime: 'Reserve Start Time',
    reserveEndTime: 'Reserve End Time',
    
    // Operation buttons
    add: 'Add',
    edit: 'Edit',
    delete: 'Delete',
    export: 'Export',
    search: 'Search',
    reset: 'Reset',
    submit: 'Submit',
    cancel: 'Cancel',
    
    // Search form placeholders
    searchPlaceholder: {
      email: 'Please enter reservant email',
      status: 'Please select status',
      fullName: 'Please enter full name',
      phoneNumber: 'Please enter phone number',
      peopleCount: 'Please enter people count'
    },
    
    // Form placeholders
    placeholder: {
      activityId: 'Activity ID (non-editable)',
      slotId: 'Please select time slot',
      reservationDate: 'Please select reservation date',
      email: 'Please enter reservant email',
      status: 'Please select status',
      number: 'Please enter hours',
      fullName: 'Please enter full name',
      phoneNumber: 'Please enter phone number',
      price: 'Please enter price',
      peopleCount: 'Please enter people count',
      reserveStartTime: 'Please select reserve start time',
      reserveEndTime: 'Please select reserve end time'
    },
    
    // Status options
    statusOptions: {
      pending: 'Pending',
      confirmed: 'Confirmed',
      cancelled: 'Cancelled',
      attended: 'Attended'
    },
    
    // Validation rules
    rules: {
      reservationId: 'Reservation ID cannot be empty',
      activityId: 'Related activity ID cannot be empty',
      slotId: 'Related time slot ID cannot be empty',
      reservationDate: 'Reservation date cannot be empty',
      email: 'Reservant email cannot be empty',
      status: 'Status cannot be empty'
    },
    
    // Table column headers
    table: {
      reservationId: 'Reservation ID',
      reservationDate: 'Reservation Date',
      slotStartTime: 'Start Time',
      slotEndTime: 'End Time',
      email: 'Reservant Email',
      status: 'Status',
      number: 'Hours',
      fullName: 'Full Name',
      phoneNumber: 'Phone',
      price: 'Price',
      peopleCount: 'Party Size',
      operation: 'Operation'
    },
    
    // Dialog titles
    dialog: {
      add: 'Add Reservation',
      edit: 'Edit Reservation'
    },
    
    // Messages
    messages: {
      operationSuccess: 'Operation successful',
      deleteSuccess: 'Delete successful',
      deleteConfirm: 'Are you sure to delete reservation with ID "{id}"?',
      cancelSuccess: 'Reservation cancelled successfully',
      cancelConfirm: 'Are you sure to cancel reservation with ID "{id}"?',
      getTimeSlotsListFailed: 'Failed to get time slots list',
      getReservationListFailed: 'Failed to get reservation list',
      unknownStatus: 'Unknown Status'
    },
    
    // Tooltips
    tooltip: {
      edit: 'Edit',
      delete: 'Delete',
      cancel: 'Cancel Reservation'
    },
    
    // Other texts
    activityIdEditTip: 'Activity ID cannot be modified in edit mode',
    selectedTimeSlot: 'Selected Time Slot: ',
    maxReservable: 'Max Reservable Quantity: ',
    currentStatus: 'Current Status: '
  },
  // Email Template Management Page Internationalization
  emailTemplate: {
    // Basic fields
    id: 'ID',
    emailTemplate: 'Template Content',
    status: 'Status',
    remark: 'Email Template',
    
    // Operation buttons
    add: 'Add',
    edit: 'Edit',
    delete: 'Delete',
    export: 'Export',
    search: 'Search',
    reset: 'Reset',
    submit: 'Submit',
    cancel: 'Cancel',
    
    // Search form placeholders
    searchPlaceholder: {
      status: 'Please select status'
    },
    
    // Form placeholders
    placeholder: {
      remark: 'Please select template',
      status: 'Please select status'
    },
    
    // Status options
    statusOptions: {
      available: 'Available',
      unavailable: 'Unavailable'
    },
    
    // Validation rules
    rules: {
      id: 'ID cannot be empty',
      emailTemplate: 'Email template content cannot be empty',
      status: 'Status cannot be empty',
      remark: 'Email template type cannot be empty'
    },
    
    // Table column headers
    table: {
      remark: 'Email Template',
      emailTemplate: 'Template Content',
      status: 'Status',
      operation: 'Operation'
    },
    
    // Dialog titles
    dialog: {
      add: 'Add Email Template',
      edit: 'Edit Email Template'
    },
    
    // Messages
    messages: {
      operationSuccess: 'Operation successful',
      deleteSuccess: 'Delete successful',
      deleteConfirm: 'Are you sure to delete email template with ID "{id}"?',
      getDictDataFailed: 'Failed to get dictionary data'
    },
    
    // Tooltips
    tooltip: {
      edit: 'Edit',
      delete: 'Delete'
    }
  },
  // 导航栏国际化
  navbar: {
    full: 'Full Screen',
    language: 'Language',
    dashboard: 'Dashboard',
    document: 'Document',
    message: 'Message',
    layoutSize: 'Layout Size',
    selectTenant: 'Select Tenant',
    layoutSetting: 'Layout Setting',
    personalCenter: 'Personal Center',
    logout: 'Logout'
  }
};
