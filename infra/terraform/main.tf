locals {
  private_ips = {
    db          = "10.0.1.10"
    exchange_db = "10.0.1.11"
    exchange    = "10.0.1.20"
    securities  = "10.0.1.30"
    loadgen     = "10.0.1.40"
    client      = "10.0.1.50"
  }

  deploy_dirs = {
    db          = "db"
    exchange_db = "exchange-db"
    exchange    = "exchange"
    securities  = "securities"
    loadgen     = "monitoring"
    client      = "client"
  }
}

data "aws_ssm_parameter" "ubuntu_arm64" {
  name = "/aws/service/canonical/ubuntu/server/24.04/stable/current/arm64/hvm/ebs-gp3/ami-id"
}

resource "aws_vpc" "main" {
  cidr_block           = "10.0.0.0/16"
  enable_dns_hostnames = true

  tags = { Name = "securities-load-test" }
}

resource "aws_internet_gateway" "main" {
  vpc_id = aws_vpc.main.id
}

resource "aws_subnet" "public" {
  vpc_id                  = aws_vpc.main.id
  cidr_block              = "10.0.1.0/24"
  availability_zone       = var.availability_zone
  map_public_ip_on_launch = true

  tags = { Name = "securities-load-test-public" }
}

resource "aws_route_table" "public" {
  vpc_id = aws_vpc.main.id

  route {
    cidr_block = "0.0.0.0/0"
    gateway_id = aws_internet_gateway.main.id
  }
}

resource "aws_route_table_association" "public" {
  subnet_id      = aws_subnet.public.id
  route_table_id = aws_route_table.public.id
}

resource "aws_security_group" "loadgen" {
  name   = "securities-loadgen"
  vpc_id = aws_vpc.main.id

  ingress {
    description = "Grafana"
    from_port   = 3000
    to_port     = 3000
    protocol    = "tcp"
    cidr_blocks = [var.my_ip_cidr]
  }

  ingress {
    description = "Prometheus"
    from_port   = 9090
    to_port     = 9090
    protocol    = "tcp"
    cidr_blocks = [var.my_ip_cidr]
  }

  ingress {
    description = "Tempo OTLP from servers in the subnet"
    from_port   = 4318
    to_port     = 4318
    protocol    = "tcp"
    cidr_blocks = [aws_subnet.public.cidr_block]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}

resource "aws_security_group" "client" {
  name   = "securities-client"
  vpc_id = aws_vpc.main.id

  ingress {
    description = "Web client"
    from_port   = 80
    to_port     = 80
    protocol    = "tcp"
    cidr_blocks = [var.my_ip_cidr]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}

resource "aws_security_group" "securities" {
  name   = "securities-server"
  vpc_id = aws_vpc.main.id

  ingress {
    description     = "k6 and Prometheus"
    from_port       = 8081
    to_port         = 8081
    protocol        = "tcp"
    security_groups = [aws_security_group.loadgen.id]
  }

  ingress {
    description     = "Web client proxy"
    from_port       = 8081
    to_port         = 8081
    protocol        = "tcp"
    security_groups = [aws_security_group.client.id]
  }

  ingress {
    description = "k6 from my local machine"
    from_port   = 8081
    to_port     = 8081
    protocol    = "tcp"
    cidr_blocks = [var.my_ip_cidr]
  }

  ingress {
    description     = "node_exporter"
    from_port       = 9100
    to_port         = 9100
    protocol        = "tcp"
    security_groups = [aws_security_group.loadgen.id]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}

resource "aws_security_group" "exchange" {
  name   = "securities-exchange"
  vpc_id = aws_vpc.main.id

  ingress {
    description     = "Securities server and Prometheus"
    from_port       = 8080
    to_port         = 8080
    protocol        = "tcp"
    security_groups = [aws_security_group.securities.id, aws_security_group.loadgen.id]
  }

  ingress {
    description     = "node_exporter"
    from_port       = 9100
    to_port         = 9100
    protocol        = "tcp"
    security_groups = [aws_security_group.loadgen.id]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}

resource "aws_security_group" "db" {
  name   = "securities-db"
  vpc_id = aws_vpc.main.id

  ingress {
    description     = "Securities MySQL"
    from_port       = 3306
    to_port         = 3306
    protocol        = "tcp"
    security_groups = [aws_security_group.securities.id]
  }

  ingress {
    description     = "MySQL exporter"
    from_port       = 9104
    to_port         = 9104
    protocol        = "tcp"
    security_groups = [aws_security_group.loadgen.id]
  }

  ingress {
    description     = "node_exporter"
    from_port       = 9100
    to_port         = 9100
    protocol        = "tcp"
    security_groups = [aws_security_group.loadgen.id]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}

resource "aws_security_group" "exchange_db" {
  name   = "securities-exchange-db"
  vpc_id = aws_vpc.main.id

  ingress {
    description     = "Exchange MySQL"
    from_port       = 3306
    to_port         = 3306
    protocol        = "tcp"
    security_groups = [aws_security_group.exchange.id]
  }

  ingress {
    description     = "MySQL exporter"
    from_port       = 9104
    to_port         = 9104
    protocol        = "tcp"
    security_groups = [aws_security_group.loadgen.id]
  }

  ingress {
    description     = "node_exporter"
    from_port       = 9100
    to_port         = 9100
    protocol        = "tcp"
    security_groups = [aws_security_group.loadgen.id]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}

resource "aws_iam_role" "ssm" {
  name = "securities-load-test-ssm"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "ec2.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_role_policy_attachment" "ssm" {
  role       = aws_iam_role.ssm.name
  policy_arn = "arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore"
}

resource "aws_iam_instance_profile" "ssm" {
  name = "securities-load-test-ssm"
  role = aws_iam_role.ssm.name
}

locals {
  security_groups = {
    db          = aws_security_group.db.id
    exchange_db = aws_security_group.exchange_db.id
    exchange    = aws_security_group.exchange.id
    securities  = aws_security_group.securities.id
    loadgen     = aws_security_group.loadgen.id
    client      = aws_security_group.client.id
  }
}

resource "aws_instance" "node" {
  for_each = local.private_ips

  ami                    = data.aws_ssm_parameter.ubuntu_arm64.value
  instance_type          = var.instance_types[each.key]
  subnet_id              = aws_subnet.public.id
  private_ip             = each.value
  vpc_security_group_ids = [local.security_groups[each.key]]
  iam_instance_profile   = aws_iam_instance_profile.ssm.name

  dynamic "credit_specification" {
    for_each = startswith(var.instance_types[each.key], "t") ? [1] : []
    content {
      cpu_credits = "unlimited"
    }
  }

  metadata_options {
    http_endpoint = "enabled"
    http_tokens   = "required"
  }

  root_block_device {
    volume_size = 20
    volume_type = "gp3"
  }

  user_data = templatefile("${path.module}/user_data.sh.tftpl", {
    repo_url               = var.repo_url
    repo_branch            = var.repo_branch
    deploy_dir             = local.deploy_dirs[each.key]
    grafana_admin_password = each.key == "loadgen" ? var.grafana_admin_password : ""
    jwt_secret             = each.key == "securities" ? var.jwt_secret : ""
  })
  user_data_replace_on_change = true

  tags = { Name = "securities-${each.key}" }

  depends_on = [aws_route_table_association.public]
}
