variable "region" {
  type    = string
  default = "ap-northeast-2"
}

variable "availability_zone" {
  type    = string
  default = "ap-northeast-2a"
}

variable "my_ip_cidr" {
  type        = string
  description = "Grafana와 Prometheus에 접속할 내 IP (예: 1.2.3.4/32)"
}

variable "repo_url" {
  type    = string
  default = "https://github.com/sangyunpark99/Securities.git"
}

variable "repo_branch" {
  type    = string
  default = "develop"
}

variable "grafana_admin_password" {
  type      = string
  sensitive = true
}

variable "jwt_secret" {
  type        = string
  sensitive   = true
  description = "증권 서버 JWT 서명 키 (base64, 예: openssl rand -base64 32)"
}

variable "instance_types" {
  type = object({
    db          = string
    exchange_db = string
    exchange    = string
    securities  = string
    loadgen     = string
    client      = string
  })
  default = {
    db          = "t4g.medium"
    exchange_db = "t4g.medium"
    exchange    = "t4g.medium"
    securities  = "t4g.medium"
    loadgen     = "t4g.small"
    client      = "t4g.micro"
  }
}
